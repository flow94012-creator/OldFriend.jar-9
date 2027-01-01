package com.oldfriend.dream;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.oldfriend.OldFriendMod;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = OldFriendMod.MODID)
public class DreamEvents {

    @SubscribeEvent
    public static void onSleep(PlayerSleepInBedEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (DreamManager.sleepBlocked(p)) {
            e.setResult(Player.BedSleepingProblem.OTHER_PROBLEM);
            p.displayClientMessage(Component.literal("You can't fall asleep... / Ты не можешь уснуть..."), true);
        }
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        if (p.isSleeping() && p.getSleepTimer() == 40 && !DreamManager.sleepBlocked(p)) DreamManager.onSleepLong(p);
        DreamManager.tickPlayer(p);
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END) { Scheduler.tick(); BuildQueue.tick(); }
    }

    // In the dreams: no damage, no breaking, no placing
    @SubscribeEvent
    public static void attack(LivingAttackEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && DreamManager.inDream(p.level())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void breakBlock(BlockEvent.BreakEvent e) {
        if (DreamManager.inDream(e.getPlayer().level())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void placeBlock(BlockEvent.EntityPlaceEvent e) {
        if (e.getEntity() != null && DreamManager.inDream(e.getEntity().level())) e.setCanceled(true);
    }

    // the apology in the final dream is typed in the chat
    @SubscribeEvent
    public static void chat(ServerChatEvent e) {
        StoryManager.onChat(e.getPlayer(), e.getRawText());
    }

    // reading the diary in the mine (dream 5) triggers the hallucination
    @SubscribeEvent
    public static void rightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (e.getEntity() instanceof ServerPlayer p && p.level().dimension() == DreamManager.FINAL && e.getPos().equals(FinalBuilder.MINE_BOOK))
            StoryManager.onBookRead(p);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (DreamManager.data(p).getBoolean("banned")) {     // the friend banned you from this world
            p.connection.disconnect(Component.literal("Old Friend banned you from this world.\nСтарый Друг забанил тебя в этом мире."));
            return;
        }
        DreamManager.reset(p.getUUID());
        var d = DreamManager.data(p);
        if (d.getInt("dream") > 0 || d.contains("stash")) Scheduler.later(20, () -> DreamManager.wakeUp(p, false));
    }

    // Debug / testing commands (need op):
    //   /oldfriend stage <0-7>     set story stage (0 start, 1-3 dreams, 4 lobby night, 5 hunt, 6 good end, 7 bad end)
    //   /oldfriend dream <1-5>     jump straight into a dream
    //   /oldfriend scare           trigger a random scare of the normal world
    //   /oldfriend wake            leave the dream
    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("oldfriend").requires(s -> s.hasPermission(2))
            .then(Commands.literal("stage").then(Commands.argument("n", IntegerArgumentType.integer(0, 7)).executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                DreamManager.data(p).putInt("stage", IntegerArgumentType.getInteger(c, "n"));
                DreamManager.data(p).remove("noSleepDay");
                c.getSource().sendSuccess(() -> Component.literal("stage set"), false);
                return 1;
            })))
            .then(Commands.literal("dream").then(Commands.argument("n", IntegerArgumentType.integer(1, 5)).executes(c -> {
                DreamManager.enterDream(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "n"));
                return 1;
            })))
            .then(Commands.literal("haunt").then(Commands.argument("level", IntegerArgumentType.integer(0, 5)).executes(c -> {
                StoryManager.debugHaunt(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "level"));
                return 1;
            })))
            .then(Commands.literal("scare").executes(c -> {
                AmbientHorror.forceNow(c.getSource().getPlayerOrException());
                return 1;
            }))
            .then(Commands.literal("wake").executes(c -> {
                DreamManager.wakeUp(c.getSource().getPlayerOrException(), false);
                return 1;
            })));
    }
}
