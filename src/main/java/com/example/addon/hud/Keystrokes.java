package com.example.addon.hud;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.meteor.MouseClickEvent;
import meteordevelopment.meteorclient.systems.hud.HudElement;
import meteordevelopment.meteorclient.systems.hud.HudElementInfo;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.misc.input.KeyAction;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class Keystrokes extends HudElement {
    public static final HudElementInfo<Keystrokes> INFO = new HudElementInfo<>(
        AddonTemplate.HUD_GROUP, "keystrokes", "Displays movement keys, mouse buttons and clicks per second.", Keystrokes::new
    );

    private static final int CELL = 20;
    private static final int GAP = 2;
    // GLFW mouse button IDs: left = 0, right = 1. Avoid a direct LWJGL compile dependency.
    private static final int LEFT_MOUSE_BUTTON = 0;
    private static final int RIGHT_MOUSE_BUTTON = 1;
    private static final Color BACKGROUND = new Color(18, 18, 22, 170);
    private static final Color ACTIVE = new Color(75, 190, 120, 220);
    private static final Color TEXT = new Color(255, 255, 255, 255);
    private static final long CPS_WINDOW = 1000L;
    private static final long[] LEFT_CLICKS = new long[32];
    private static final long[] RIGHT_CLICKS = new long[32];
    private static int leftIndex;
    private static int rightIndex;
    private static boolean leftDown;
    private static boolean rightDown;

    public Keystrokes() {
        super(INFO);
        MeteorClient.EVENT_BUS.subscribe(this);
    }

    @Override
    public void render(HudRenderer renderer) {
        boolean up = mc != null && mc.options.keyUp.isDown();
        boolean left = mc != null && mc.options.keyLeft.isDown();
        boolean down = mc != null && mc.options.keyDown.isDown();
        boolean right = mc != null && mc.options.keyRight.isDown();

        int width = CELL * 3 + GAP * 2;
        int height = CELL * 4 + GAP * 3;
        setSize(width, height);

        drawKey(renderer, "W", x + CELL + GAP, y, up);
        drawKey(renderer, "A", x, y + CELL + GAP, left);
        drawKey(renderer, "S", x + CELL + GAP, y + CELL + GAP, down);
        drawKey(renderer, "D", x + (CELL + GAP) * 2, y + CELL + GAP, right);

        long now = System.currentTimeMillis();
        int leftCps = countRecent(LEFT_CLICKS, now);
        int rightCps = countRecent(RIGHT_CLICKS, now);
        drawKey(renderer, "LMB " + leftCps, x, y + (CELL + GAP) * 2, leftDown, CELL + 10);
        drawKey(renderer, "RMB " + rightCps, x + CELL + GAP + 10, y + (CELL + GAP) * 2, rightDown, CELL + 10);
        drawKey(renderer, "SPACE", x, y + (CELL + GAP) * 3, mc != null && mc.options.keyJump.isDown(), width);
    }

    private void drawKey(HudRenderer renderer, String label, int drawX, int drawY, boolean pressed) {
        drawKey(renderer, label, drawX, drawY, pressed, CELL);
    }

    private void drawKey(HudRenderer renderer, String label, int drawX, int drawY, boolean pressed, int cellWidth) {
        renderer.quad(drawX, drawY, cellWidth, CELL, pressed ? ACTIVE : BACKGROUND);
        double textWidth = renderer.textWidth(label, true);
        double textHeight = renderer.textHeight(true);
        renderer.text(label, drawX + (cellWidth - textWidth) / 2.0, drawY + (CELL - textHeight) / 2.0, TEXT, true);
    }

    private static int countRecent(long[] clicks, long now) {
        int count = 0;
        for (long click : clicks) {
            if (click != 0 && now - click < CPS_WINDOW) count++;
        }
        return count;
    }

    @EventHandler
    private void onMouseClick(MouseClickEvent event) {
        int button = event.button();
        boolean pressed = event.action == KeyAction.Press;
        boolean released = event.action == KeyAction.Release;
        if (button == LEFT_MOUSE_BUTTON) {
            if (pressed) LEFT_CLICKS[leftIndex++ & 31] = System.currentTimeMillis();
            if (pressed || released) leftDown = pressed;
        } else if (button == RIGHT_MOUSE_BUTTON) {
            if (pressed) RIGHT_CLICKS[rightIndex++ & 31] = System.currentTimeMillis();
            if (pressed || released) rightDown = pressed;
        }
    }
}
