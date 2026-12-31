package incursion;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import incursion.core.Rules;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class Incursion implements ModInitializer {
    public static final IncursionEvent EVENT = new IncursionEvent();
    public static Item GAUNTLET;
    public static EntityType<ShardEntity> SHARD;
    public static EntityType<NodeEntity> NODE;

    static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("incursion", path); }

    @Override
    public void onInitialize() {
        GAUNTLET = Registry.register(BuiltInRegistries.ITEM, id("gauntlet"), new GauntletItem(new Item.Properties().stacksTo(1)));
        SHARD = Registry.register(BuiltInRegistries.ENTITY_TYPE, id("shard"),
            EntityType.Builder.<ShardEntity>of(ShardEntity::new, MobCategory.MISC).sized(1, 1)
                .clientTrackingRange(32).updateInterval(1).noSave().fireImmune().build("shard"));
        NODE = Registry.register(BuiltInRegistries.ENTITY_TYPE, id("node"),
            EntityType.Builder.<NodeEntity>of(NodeEntity::new, MobCategory.MISC).sized(3, 3)
                .clientTrackingRange(32).updateInterval(1).noSave().fireImmune().build("node"));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> e.accept(GAUNTLET));

        PayloadTypeRegistry.playC2S().register(Payloads.Action.TYPE, Payloads.Action.CODEC);
        PayloadTypeRegistry.playS2C().register(Payloads.Status.TYPE, Payloads.Status.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Payloads.Action.TYPE, (p, ctx) -> {
            ServerPlayer player = ctx.player();
            if (!player.getInventory().contains(new ItemStack(GAUNTLET))) return;
            switch (p.action()) {
                case 0 -> EVENT.equip(player, p.a(), p.b());
                case 1 -> EVENT.start(player, p.a() >= 0 && p.a() < Rules.Crisis.values().length ? Rules.Crisis.values()[p.a()] : null, null);
                case 2 -> EVENT.requestStop(player);
                case 3 -> EVENT.replay(player);
                default -> {}
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(EVENT::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> EVENT.restoreFlight(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> EVENT.leave(handler.player));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> EVENT.stop(server));

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> {
            LiteralArgumentBuilder<CommandSourceStack> start = Commands.literal("start")
                .executes(c -> { EVENT.start(c.getSource().getPlayerOrException(), null, null); return 1; });
            for (Rules.Crisis crisis : Rules.Crisis.values()) {
                start.then(Commands.literal(crisis.name().toLowerCase())
                    .executes(c -> { EVENT.start(c.getSource().getPlayerOrException(), crisis, null); return 1; }));
            }
            dispatcher.register(Commands.literal("incursion")
                .then(start)
                .then(Commands.literal("stop").executes(c -> { EVENT.requestStop(c.getSource().getPlayerOrException()); return 1; }))
                .then(Commands.literal("replay").executes(c -> { EVENT.replay(c.getSource().getPlayerOrException()); return 1; }))
                .then(Commands.literal("reset").requires(s -> s.hasPermission(2))
                    .executes(c -> { EVENT.reset(c.getSource().getServer()); return 1; }))
                .then(Commands.literal("disable").requires(s -> s.hasPermission(2))
                    .executes(c -> { EVENT.setDisabled(c.getSource().getServer(), true); return 1; }))
                .then(Commands.literal("enable").requires(s -> s.hasPermission(2))
                    .executes(c -> { EVENT.setDisabled(c.getSource().getServer(), false); return 1; }))
                .then(Commands.literal("give").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!p.getInventory().contains(new ItemStack(GAUNTLET)) && !p.getInventory().add(new ItemStack(GAUNTLET)))
                        EVENT.tell(p, "Free an inventory slot first");
                    return 1;
                })));
        });
    }
}
