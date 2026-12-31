package incursion;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** The other world. Only its theme and seed are synced; the client builds and draws the terrain. */
public class ShardEntity extends Entity {
    public static final EntityDataAccessor<Integer> THEME = SynchedEntityData.defineId(ShardEntity.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> SEED = SynchedEntityData.defineId(ShardEntity.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> STAGE = SynchedEntityData.defineId(ShardEntity.class, EntityDataSerializers.INT);

    /** Client-side cache of the generated blocks. */
    public Object clientModel;

    public ShardEntity(EntityType<? extends ShardEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(THEME, 0); b.define(SEED, 0); b.define(STAGE, 0);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean shouldRenderAtSqrDistance(double d) { return true; }
}
