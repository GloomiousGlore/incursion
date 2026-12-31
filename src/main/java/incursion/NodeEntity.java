package incursion;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** A visible collision point that players must strike. */
public class NodeEntity extends Entity {
    public static final EntityDataAccessor<Integer> DOMAIN = SynchedEntityData.defineId(NodeEntity.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Float> HEALTH = SynchedEntityData.defineId(NodeEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(NodeEntity.class, EntityDataSerializers.BOOLEAN);

    public NodeEntity(EntityType<? extends NodeEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(DOMAIN, 0); b.define(HEALTH, 100f); b.define(OPEN, true);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldRenderAtSqrDistance(double d) { return true; }
}
