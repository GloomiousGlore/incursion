package incursion.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import incursion.NodeEntity;
import incursion.core.Rules;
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

public class NodeRenderer extends EntityRenderer<NodeEntity> {
    // In Domain order: energy, dimension, reality, time, mind, precision.
    private static final Block[] LOOK = { Blocks.SHROOMLIGHT, Blocks.CRYING_OBSIDIAN, Blocks.REDSTONE_BLOCK,
        Blocks.GOLD_BLOCK, Blocks.AMETHYST_BLOCK, Blocks.DIAMOND_BLOCK };

    public NodeRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override public boolean shouldRender(NodeEntity e, Frustum f, double x, double y, double z) { return true; }
    @Override public ResourceLocation getTextureLocation(NodeEntity e) { return InventoryMenu.BLOCK_ATLAS; }

    @Override
    public void render(NodeEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float health = e.getEntityData().get(NodeEntity.HEALTH) / Rules.NODE_HP;
        boolean open = e.getEntityData().get(NodeEntity.OPEN);
        int domain = e.getEntityData().get(NodeEntity.DOMAIN);
        Block block = health <= 0 ? Blocks.SEA_LANTERN : !open ? Blocks.BLACKSTONE : LOOK[domain];
        float spin = health <= 0 ? 0 : (e.tickCount + partial) * 3;
        pose.pushPose();
        pose.translate(0, 1.5, 0);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        cube(pose, buffers, block, 0, 0, 0, health <= 0 ? 1.5f : 1.2f + health * 1.8f);
        // Six satellites; they vanish one by one as the node is sealed.
        int satellites = (int) Math.ceil(Math.max(0, health) * 6);
        for (int i = 0; i < satellites; i++) {
            double a = i * Math.PI / 3;
            cube(pose, buffers, block, (float) Math.cos(a) * 3, (float) Math.sin(a * 2), (float) Math.sin(a) * 3, 0.6f);
        }
        pose.popPose();
    }

    private static void cube(PoseStack pose, MultiBufferSource buffers, Block block, float x, float y, float z, float size) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.scale(size, size, size);
        pose.translate(-0.5, -0.5, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(block.defaultBlockState(), pose, buffers,
            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
