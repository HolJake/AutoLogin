package com.autologin;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

final class MenuKeyBinding {
    private MenuKeyBinding() {}

    static KeyMapping register() {
        try {
            // This value changed when Minecraft 26.3 replaced GLFW with SDL.
            // Read the running game's constant instead of inlining the build target's value.
            int keyF6 = InputConstants.class.getField("KEY_F6").getInt(null);
            return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.autologin.open",
                    keyF6, KeyMapping.Category.MISC));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to register AutoLogin key", e);
        }
    }
}
