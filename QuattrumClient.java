package com.quattrum;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public class QuattrumClient implements ClientModInitializer {
    private static KeyMapping hudKey, toggleKey, benchKey;
    private static boolean hud = false;

    private static long lastFrame = 0;
    private static double windowTime = 0;
    private static int windowFrames = 0;
    private static int calmSeconds = 0;
    private static double currentFps = 0;

    private static String lastInput = "";
    private static long lastInputTime = System.currentTimeMillis();
    private static int ticks = 0;

    @Override
    public void onInitializeClient() {
        Config.load();
        hudKey = key("key.quattrum.hud", GLFW.GLFW_KEY_F8);
        toggleKey = key("key.quattrum.toggle", GLFW.GLFW_KEY_F9);
        benchKey = key("key.quattrum.bench", GLFW.GLFW_KEY_F10);
        ClientTickEvents.END_CLIENT_TICK.register(QuattrumClient::tick);
        WorldRenderEvents.END.register(context -> frame());
        HudRenderCallback.EVENT.register((graphics, delta) -> drawHud(graphics));
    }

    private static KeyMapping key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyMapping(name, InputConstants.Type.KEYSYM, code, "category.quattrum"));
    }

    private static void tick(Minecraft mc) {
        State.particlesThisTick = 0;
        while (hudKey.consumeClick()) hud = !hud;
        while (toggleKey.consumeClick()) {
            if (!Benchmark.running()) {
                State.enabled = !State.enabled;
                say("Quattrum: " + (State.enabled ? "включен" : "выключен"));
            }
        }
        while (benchKey.consumeClick()) Benchmark.start();

        if (mc.player == null || mc.level == null) {
            State.hiddenItems.clear();
            State.afk = false;
            State.load = 0;
            lastInputTime = System.currentTimeMillis();
            Benchmark.cancel();
            return;
        }
        updateAfk(mc);
        if (++ticks % 10 == 0) updateItemPiles(mc);
    }

    private static void updateAfk(Minecraft mc) {
        var o = mc.options;
        String input = mc.player.getYRot() + " " + mc.player.getXRot() + " "
                + mc.mouseHandler.xpos() + " " + mc.mouseHandler.ypos();
        boolean pressed = o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown()
                || o.keyRight.isDown() || o.keyJump.isDown() || o.keyAttack.isDown() || o.keyUse.isDown();
        long now = System.currentTimeMillis();
        if (pressed || !input.equals(lastInput)) lastInputTime = now;
        lastInput = input;
        State.afk = now - lastInputTime > Config.INSTANCE.afkMinutes * 60_000L;
    }

    /** Keeps only a few item models per block. Items themselves are untouched. */
    private static void updateItemPiles(Minecraft mc) {
        State.hiddenItems.clear();
        if (!Config.INSTANCE.itemPiles) return;
        int limit = State.scaled(Config.INSTANCE.itemsPerBlock);
        Map<BlockPos, Integer> counts = new HashMap<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof ItemEntity
                    && counts.merge(entity.blockPosition(), 1, Integer::sum) > limit) {
                State.hiddenItems.add(entity.getId());
            }
        }
    }

    private static void frame() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        double seconds = lastFrame == 0 ? 0 : (now - lastFrame) / 1e9;
        lastFrame = now;
        if (seconds <= 0 || seconds > 1) return;

        Benchmark.frame(seconds);
        windowTime += seconds;
        windowFrames++;
        if (windowTime < 1) return;
        currentFps = windowFrames / windowTime;
        windowTime = 0;
        windowFrames = 0;

        // Smart mode: react to low FPS, recover slowly to avoid flapping
        boolean limited = State.afk || !mc.isWindowActive() || mc.isPaused();
        if (!Config.INSTANCE.smartMode || !State.enabled) {
            State.load = 0;
        } else if (!limited) {
            if (currentFps < Config.INSTANCE.targetFps) {
                State.load = Math.min(2, State.load + 1);
                calmSeconds = 0;
            } else if (currentFps > Config.INSTANCE.targetFps + 15 && ++calmSeconds >= 5) {
                State.load = Math.max(0, State.load - 1);
                calmSeconds = 0;
            }
        }
    }

    private static void drawHud(GuiGraphics g) {
        if (!hud) return;
        String[] lines = {
            "Quattrum: " + (State.enabled ? "ВКЛ" : "ВЫКЛ") + (State.afk ? " (АФК)" : ""),
            String.format("FPS: %.0f", currentFps),
            "Уровень нагрузки: " + State.load,
            "Отсечено частиц: " + State.particlesDropped,
            "Скрыто предметов: " + (State.enabled ? State.hiddenItems.size() : 0),
            "Пропущено деталей мобов: " + State.layersSkipped,
            Benchmark.status()
        };
        var font = Minecraft.getInstance().font;
        for (int i = 0; i < lines.length; i++) g.drawString(font, lines[i], 6, 6 + i * 11, 0xFFFFFF, true);
    }

    static void say(String text) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.displayClientMessage(Component.literal(text), false);
    }

    /** 10 s with the mod, then 10 s without, each after a 3 s warm-up. */
    static final class Benchmark {
        private static int phase = 0;      // 0 idle, 1 with mod, 2 without
        private static double time;
        private static final double[] frames = new double[20000];
        private static int count;
        private static boolean previous;
        private static String withMod;

        static boolean running() { return phase != 0; }

        static void start() {
            if (running() || Minecraft.getInstance().level == null) return;
            previous = State.enabled;
            begin(1);
            say("Тест 26 секунд. Смотри в одну точку и ничего не открывай.");
        }

        private static void begin(int next) {
            phase = next;
            time = 0;
            count = 0;
            State.enabled = next == 1;
            State.load = 0;
        }

        static void cancel() {
            if (running()) {
                phase = 0;
                State.enabled = previous;
            }
        }

        static void frame(double seconds) {
            if (!running()) return;
            time += seconds;
            if (time < 3) return;
            if (count < frames.length) frames[count++] = seconds;
            if (time < 13) return;

            Arrays.sort(frames, 0, count);
            double total = 0;
            for (int i = 0; i < count; i++) total += frames[i];
            double low = 1 / frames[Math.min(count - 1, (int) (count * 0.99))];
            String result = String.format("средний FPS %.0f, 1%% low %.0f", count / total, low);
            if (phase == 1) {
                withMod = result;
                begin(2);
            } else {
                cancel();
                say("С модом: " + withMod);
                say("Без мода: " + result);
            }
        }

        static String status() {
            return phase == 0 ? "F9 вкл/выкл, F10 тест" : phase == 1 ? "Тест: с модом..." : "Тест: без мода...";
        }
    }
}
