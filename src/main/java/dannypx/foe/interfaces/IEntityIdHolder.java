package dannypx.foe.interfaces;

/// Which entity a render state is of (so what's drawn for it can move by itself from one frame to the next).
public interface IEntityIdHolder {
    int foe$entityId();
    void foe$setEntityId(int id);
}
