package dev.anvilcraft.gtouming.doge_plus.util;

import net.minecraft.client.Minecraft;

/**
 * 修饰键状态查询。
 *
 * <p>26.1 移除了 {@code Screen.hasShiftDown()} / {@code hasControlDown()}，
 * 输入事件改为携带修饰键，非事件上下文只能查按键绑定状态。</p>
 */
public final class KeyModifiers {

    private KeyModifiers() {
    }

    public static boolean isShiftDown() {
        return Minecraft.getInstance().options.keyShift.isDown();
    }

    public static boolean isControlDown() {
        return Minecraft.getInstance().options.keySprint.isDown();
    }
}
