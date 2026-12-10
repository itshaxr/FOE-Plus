package dannypx.foe.handler.store;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Turns an .mp3, an .mp4/.m4a (AAC) or a .wav into plain 16-bit sound the game can play, so your own sounds don't
 * have to be converted to .ogg first. Pure Java (JLayer for MP3, JCodec for MP4/AAC), no game types: it can be tested.
 */
public final class AudioDecode {
    private AudioDecode() {}

    /// Decoded sound: 16-bit signed little-endian samples, `channels` interleaved, at `rate`.
    public record Pcm(int rate, int channels, byte[] data) {
        public double seconds() {
            return data.length / (2.0 * Math.max(1, channels) * Math.max(1, rate));
        }
    }

    /// The file types that are decoded here (.ogg plays as the game plays it).
    public static boolean decodes(String file) {
        String f = file.toLowerCase(Locale.ROOT);
        return f.endsWith(".mp3") || f.endsWith(".mp4") || f.endsWith(".m4a") || f.endsWith(".wav");
    }

    /// Longest sound kept: anything past this is cut (a whole song as a catch sound is a mistake).
    static final double MAX_SECONDS = 30.0;

    public static Pcm decode(Path file) throws IOException {
        String f = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (f.endsWith(".mp3")) return mp3(file);
        if (f.endsWith(".wav")) return wav(file);
        return mp4(file);
    }

    static Pcm mp3(Path file) throws IOException {
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
            javazoom.jl.decoder.Bitstream bits = new javazoom.jl.decoder.Bitstream(in);
            javazoom.jl.decoder.Decoder dec = new javazoom.jl.decoder.Decoder();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            int rate = 0, channels = 0;
            long limit = Long.MAX_VALUE;
            while (true) {
                javazoom.jl.decoder.Header h = bits.readFrame();
                if (h == null) break;
                javazoom.jl.decoder.SampleBuffer buf = (javazoom.jl.decoder.SampleBuffer) dec.decodeFrame(h, bits);
                if (rate == 0) {
                    rate = dec.getOutputFrequency();
                    channels = dec.getOutputChannels();
                    limit = (long) (MAX_SECONDS * rate * channels * 2);
                }
                short[] s = buf.getBuffer();
                int n = buf.getBufferLength();
                for (int i = 0; i < n; i++) { out.write(s[i] & 0xFF); out.write((s[i] >> 8) & 0xFF); }
                bits.closeFrame();
                if (out.size() >= limit) break;
            }
            if (rate == 0) throw new IOException("no MP3 sound in " + file.getFileName());
            return new Pcm(rate, channels, out.toByteArray());
        } catch (javazoom.jl.decoder.JavaLayerException e) {
            throw new IOException("couldn't read the MP3 " + file.getFileName() + ": " + e.getMessage(), e);
        }
    }

    static Pcm mp4(Path file) throws IOException {
        try (var ch = org.jcodec.common.io.NIOUtils.readableChannel(file.toFile())) {
            var demuxer = org.jcodec.containers.mp4.demuxer.MP4Demuxer.createMP4Demuxer(ch);
            if (demuxer.getAudioTracks().isEmpty()) throw new IOException("no sound in " + file.getFileName());
            var track = demuxer.getAudioTracks().get(0);
            ByteBuffer cfg = track.getMeta().getCodecPrivate();
            byte[] cfgBytes = new byte[cfg.remaining()];
            cfg.duplicate().get(cfgBytes);
            // JAAD's own decoder (JCodec's wrapper round it gave silence for most frames)
            // only the AudioSpecificConfig itself (2 bytes for AAC-LC): the extension after it (an SBR flag that
            // says "none") made JAAD decode near-silence
            if (cfgBytes.length > 2 && ((cfgBytes[0] & 0xFF) >> 3) == 2) cfgBytes = java.util.Arrays.copyOf(cfgBytes, 2);
            var dec = new net.sourceforge.jaad.aac.Decoder(cfgBytes);
            var buf = new net.sourceforge.jaad.aac.SampleBuffer();
            buf.setBigEndian(false);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            int rate = 0, channels = 0;
            long limit = Long.MAX_VALUE;
            org.jcodec.common.model.Packet p;
            while ((p = track.nextFrame()) != null) {
                ByteBuffer frame = p.getData();
                byte[] fb = new byte[frame.remaining()];
                frame.duplicate().get(fb);
                // JCodec hands each frame back with an ADTS header in front (0xFFF…): JAAD wants the bare frame
                if (fb.length > 9 && (fb[0] & 0xFF) == 0xFF && (fb[1] & 0xF0) == 0xF0) {
                    int head = (fb[1] & 1) == 1 ? 7 : 9;
                    fb = java.util.Arrays.copyOfRange(fb, head, fb.length);
                }
                try {
                    dec.decodeFrame(fb, buf);
                } catch (net.sourceforge.jaad.aac.AACException e) {
                    continue;   // one bad frame: skip it
                }
                if (rate == 0) {
                    rate = buf.getSampleRate();
                    channels = buf.getChannels();
                    limit = (long) (MAX_SECONDS * rate * channels * 2);
                }
                out.write(buf.getData());
                if (out.size() >= limit) break;
            }
            if (rate == 0) throw new IOException("no AAC sound in " + file.getFileName());
            byte[] data = out.toByteArray();
            // the AAC decoder can't do every AAC trick (noise substitution, which ffmpeg's own encoder uses): those
            // frames come out silent. Mostly silent means it couldn't read this one: better said than played as nothing.
            if (silentShare(data, channels) > 0.6) throw new IOException(file.getFileName() + " uses an AAC kind FOE+ can't read yet: convert it to .mp3 or .ogg");
            return new Pcm(rate, channels, data);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("couldn't read " + file.getFileName() + ": " + e.getMessage(), e);
        }
    }

    /// The share of 1024-sample blocks that are exact silence. Package-private for tests.
    static double silentShare(byte[] data, int channels) {
        int step = Math.max(1, channels) * 2 * 1024, blocks = 0, silent = 0;
        for (int o = 0; o + step <= data.length; o += step) {
            blocks++;
            boolean zero = true;
            for (int i = o; i < o + step; i++) if (data[i] != 0) { zero = false; break; }
            if (zero) silent++;
        }
        return blocks == 0 ? 0 : silent / (double) blocks;
    }

    static Pcm wav(Path file) throws IOException {
        try (var ais = javax.sound.sampled.AudioSystem.getAudioInputStream(file.toFile())) {
            var src = ais.getFormat();
            var target = new javax.sound.sampled.AudioFormat(src.getSampleRate(), 16, Math.min(2, src.getChannels()), true, false);
            try (var conv = javax.sound.sampled.AudioSystem.getAudioInputStream(target, ais)) {
                byte[] all = conv.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, (long) (MAX_SECONDS * target.getSampleRate() * target.getChannels() * 2)));
                return new Pcm((int) target.getSampleRate(), target.getChannels(), all);
            }
        } catch (javax.sound.sampled.UnsupportedAudioFileException e) {
            throw new IOException("couldn't read the WAV " + file.getFileName(), e);
        }
    }
}
