package incursion.client;

import com.mojang.blaze3d.vertex.PoseStack;
import incursion.ShardEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Draws the falling world: a 120-block-wide slab of terrain made of 3-block voxels. */
public class ShardRenderer extends EntityRenderer<ShardEntity> {
    private static final int R = 20, S = 3;

    private record Voxel(int x, int y, int z, BlockState state) {}

    /** ground, soil, rock, wall, roof, trunk, crown */
    private static final Block[][] THEMES = {
        { Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.STONE, Blocks.OAK_PLANKS, Blocks.BRICKS, Blocks.OAK_LOG, Blocks.MOSS_BLOCK },
        { Blocks.END_STONE, Blocks.END_STONE, Blocks.OBSIDIAN, Blocks.PURPUR_BLOCK, Blocks.PURPUR_PILLAR, Blocks.PURPUR_PILLAR, Blocks.PURPLE_WOOL },
        { Blocks.CRIMSON_NYLIUM, Blocks.NETHERRACK, Blocks.BLACKSTONE, Blocks.NETHER_BRICKS, Blocks.RED_NETHER_BRICKS, Blocks.CRIMSON_STEM, Blocks.NETHER_WART_BLOCK },
        { Blocks.SAND, Blocks.SANDSTONE, Blocks.TERRACOTTA, Blocks.CUT_SANDSTONE, Blocks.ORANGE_TERRACOTTA, Blocks.STRIPPED_ACACIA_LOG, Blocks.ACACIA_PLANKS },
        { Blocks.SCULK, Blocks.DEEPSLATE, Blocks.DEEPSLATE, Blocks.DEEPSLATE_BRICKS, Blocks.DARK_PRISMARINE, Blocks.DARK_OAK_LOG, Blocks.WARPED_WART_BLOCK },
        { Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.SPRUCE_LOG, Blocks.PRISMARINE },
    };

    public ShardRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override public boolean shouldRender(ShardEntity e, Frustum f, double x, double y, double z) { return true; }
    @Override public ResourceLocation getTextureLocation(ShardEntity e) { return InventoryMenu.BLOCK_ATLAS; }

    private static int height(int x, int z, int seed) {
        double o = (seed & 1023) * 0.1;
        return (int) Math.round(1.6 + Math.sin(x * 0.27 + o) * 1.4 + Math.cos(z * 0.21 + o * 2) * 1.4);
    }

    private static boolean inside(int x, int z, int seed) {
        double edge = R - 2 + 2 * Math.sin(Math.atan2(z, x) * 7 + seed % 7);
        return x * x + z * z <= edge * edge;
    }

    private static List<Voxel> build(int theme, int seed) {
        Block[] t = THEMES[theme];
        List<Voxel> out = new ArrayList<>();
        Random random = new Random(seed);
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            if (!inside(x, z, seed)) continue;
            int top = height(x, z, seed);
            int bottom = -1 - (int) (5 * (1 - Math.sqrt(x * x + z * z) / R)) - random.nextInt(2);
            boolean rim = !inside(x + 1, z, seed) || !inside(x - 1, z, seed) || !inside(x, z + 1, seed) || !inside(x, z - 1, seed);
            out.add(new Voxel(x, top, z, t[0].defaultBlockState()));
            out.add(new Voxel(x, bottom, z, t[2].defaultBlockState()));
            int low = rim ? bottom : Math.min(top, Math.min(Math.min(height(x + 1, z, seed), height(x - 1, z, seed)),
                Math.min(height(x, z + 1, seed), height(x, z - 1, seed))));
            for (int y = low + (rim ? 1 : 0); y < top; y++) out.add(new Voxel(x, y, z, t[y > top - 3 ? 1 : 2].defaultBlockState()));
        }
        // Village of houses, then trees, then a tower: recognizable from the ground.
        for (int i = 0; i < 7; i++) {
            double a = i * 0.9 + random.nextDouble();
            int cx = (int) (Math.cos(a) * 11), cz = (int) (Math.sin(a) * 11), y = height(cx, cz, seed) + 1;
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                if (Math.abs(x) == 2 || Math.abs(z) == 2)
                    for (int h = 0; h < 2; h++) out.add(new Voxel(cx + x, y + h, cz + z, (h == 1 && (x == 0 || z == 0) ? Blocks.GLOWSTONE : t[3]).defaultBlockState()));
                out.add(new Voxel(cx + x, y + 2, cz + z, t[4].defaultBlockState()));
                if (Math.abs(x) < 2 && Math.abs(z) < 2) out.add(new Voxel(cx + x, y + 3, cz + z, t[4].defaultBlockState()));
            }
        }
        for (int i = 0; i < 18; i++) {
            int x = random.nextInt(29) - 14, z = random.nextInt(29) - 14, y = height(x, z, seed) + 1;
            for (int h = 0; h < 3; h++) out.add(new Voxel(x, y + h, z, t[5].defaultBlockState()));
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) out.add(new Voxel(x + dx, y + 3, z + dz, t[6].defaultBlockState()));
            out.add(new Voxel(x, y + 4, z, t[6].defaultBlockState()));
        }
        for (int h = 0; h < 12; h++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            if (x != 0 || z != 0) out.add(new Voxel(x, height(0, 0, seed) + 1 + h, z, (h == 11 ? Blocks.GLOWSTONE : t[3]).defaultBlockState()));
        // Hanging mountain spire that physically reaches your terrain at the collision stage (about 33 blocks).
        for (int d = 1; d <= 11; d++) {
            int r = d < 5 ? 2 : d < 9 ? 1 : 0;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++)
                out.add(new Voxel(x, -d, z, ((d + x + z) % 5 == 0 ? Blocks.MAGMA_BLOCK : t[2]).defaultBlockState()));
        }
        return out;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void render(ShardEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        if (e.clientModel == null)
            e.clientModel = build(e.getEntityData().get(ShardEntity.THEME), e.getEntityData().get(ShardEntity.SEED));
        int stage = e.getEntityData().get(ShardEntity.STAGE);
        float time = e.tickCount + partial;
        // Shaking grows with each stage.
        float shake = stage >= 1 && stage <= 3 ? stage * 0.12f : 0;
        pose.pushPose();
        pose.translate(Math.sin(time * 1.7) * shake, Math.sin(time * 2.3) * shake, Math.cos(time * 1.9) * shake);
        for (Voxel v : (List<Voxel>) e.clientModel) draw(pose, buffers, v.state(), v.x() * S, v.y() * S, v.z() * S, S);
        // Rocks torn upward from your world.
        if (stage == 2 || stage == 3) for (int i = 0; i < 50 * (stage - 1); i++) {
            double a = i * 2.4, r = 6 + (i * 7) % 24;
            double rise = (time * (0.15 + (i % 5) * 0.04) + i * 11) % 30;
            draw(pose, buffers, (i % 3 == 0 ? Blocks.DIRT : Blocks.STONE).defaultBlockState(),
                Math.cos(a) * r, -48 + rise, Math.sin(a) * r, 0.5f + (i % 4) * 0.3f);
        }
        pose.popPose();
    }

    private static void draw(PoseStack pose, MultiBufferSource buffers, BlockState state, double x, double y, double z, float size) {
        pose.pushPose();
        pose.translate(x - size / 2, y, z - size / 2);
        pose.scale(size, size, size);
        // Slightly dimmer underneath rocks keeps the shape readable.
        int light = y < 0 ? LightTexture.pack(9, 9) : LightTexture.FULL_BRIGHT;
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
