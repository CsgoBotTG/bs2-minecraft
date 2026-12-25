package dev.bs2mc.client;

import static dev.bs2mc.client.MenuDirection.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.lwjgl.glfw.GLFW.*;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import org.junit.jupiter.api.Test;

class MenuDirectionTest {
    private static KeyMapping binding(String name, int key) {
        return new KeyMapping("test.bs2mc." + name, key, KeyMapping.Category.MOVEMENT);
    }

    private final KeyMapping up = binding("up", GLFW_KEY_W);
    private final KeyMapping down = binding("down", GLFW_KEY_S);
    private final KeyMapping left = binding("left", GLFW_KEY_A);
    private final KeyMapping right = binding("right", GLFW_KEY_D);
    private final KeyMapping action = binding("action", GLFW_KEY_R);

    private MenuDirection press(int key) {
        return resolve(new KeyEvent(key, 0, 0), up, down, left, right, action);
    }

    @Test void movementFollowsRebindingWhileArrowsStayAvailable() {
        assertEquals(UP, press(GLFW_KEY_W));
        assertEquals(DOWN, press(GLFW_KEY_S));
        assertEquals(LEFT, press(GLFW_KEY_A));
        assertEquals(RIGHT, press(GLFW_KEY_D));
        up.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW_KEY_I));
        assertEquals(NONE, press(GLFW_KEY_W));
        assertEquals(UP, press(GLFW_KEY_I));
        assertEquals(UP, press(GLFW_KEY_UP));
        assertEquals(DOWN, press(GLFW_KEY_DOWN));
        assertEquals(LEFT, press(GLFW_KEY_LEFT));
        assertEquals(RIGHT, press(GLFW_KEY_RIGHT));
    }

    @Test void compactMouseHintsUsePhysicalButtonNumbersAfterRebinding() {
        action.setKey(InputConstants.Type.MOUSE.getOrCreate(GLFW_MOUSE_BUTTON_5));
        assertEquals("M5", Hotbar.keyLabel(action));
        action.setKey(InputConstants.Type.MOUSE.getOrCreate(GLFW_MOUSE_BUTTON_7));
        assertEquals("M7", Hotbar.keyLabel(action));
        action.setKey(InputConstants.UNKNOWN);
        assertEquals("—", Hotbar.keyLabel(action));
    }

    @Test void confirmationAndCancelAreNotMovement() {
        action.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW_KEY_J));
        for (int key : new int[]{GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE, GLFW_KEY_ESCAPE, GLFW_KEY_J}) {
            up.setKey(InputConstants.Type.KEYSYM.getOrCreate(key));
            assertEquals(NONE, press(key));
        }
    }

    @Test void listAndQuantityUseDifferentSteps() {
        assertEquals(-1, UP.step);
        assertEquals(1, DOWN.step);
        assertEquals(-1, LEFT.step);
        assertEquals(1, RIGHT.step);
        assertEquals(10, UP.quantityStep);
        assertEquals(-10, DOWN.quantityStep);
        assertEquals(-1, LEFT.quantityStep);
        assertEquals(1, RIGHT.quantityStep);
    }

    @Test void gearWrapsWithinEachColumnAndExitsToBagOnRight() {
        assertEquals(7, UP.gearSlot(1, 9, 2));
        assertEquals(2, DOWN.gearSlot(8, 9, 2));
        assertEquals(3, LEFT.gearSlot(3, 9, 2));
        assertEquals(4, RIGHT.gearSlot(3, 9, 2));
        assertEquals(3, LEFT.gearSlot(4, 9, 2));
        assertEquals(9, RIGHT.gearSlot(4, 9, 2));
    }

    @Test void allFourFingersStayOnTheSecondRow() {
        assertEquals(5, DOWN.gearSlot(1, 9, 4));
        assertEquals(6, RIGHT.gearSlot(5, 9, 4));
        assertEquals(7, RIGHT.gearSlot(6, 9, 4));
        assertEquals(8, RIGHT.gearSlot(7, 9, 4));
        assertEquals(4, UP.gearSlot(8, 9, 4));
    }

    @Test void storyNumbersKeepHundredsAndShiftEndpoints() {
        assertEquals(201, UP.number(200, false, 5, 800));
        assertEquals(199, DOWN.number(200, false, 5, 800));
        assertEquals(100, LEFT.number(200, false, 5, 800));
        assertEquals(300, RIGHT.number(200, false, 5, 800));
        assertEquals(5, LEFT.number(200, true, 5, 800));
        assertEquals(800, RIGHT.number(200, true, 5, 800));
    }
}
