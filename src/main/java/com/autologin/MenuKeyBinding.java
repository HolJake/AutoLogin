package com.autologin;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;

final class MenuKeyBinding {
    private MenuKeyBinding() {}

    static KeyMapping register() {
        // Newer 1.21 releases use a Category record instead of a string.
        // Its public field names are remapped by Fabric at runtime.
        for (Constructor<?> constructor : KeyMapping.class.getConstructors()) {
            Class<?>[] args = constructor.getParameterTypes();
            if (args.length != 4 || args[0] != String.class || args[1] != InputConstants.Type.class
                    || args[2] != int.class) continue;
            try {
                Object category = args[3] == String.class ? "key.categories.misc" : miscCategory(args[3]);
                KeyMapping mapping = (KeyMapping) constructor.newInstance("key.autologin.open",
                        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F6, category);
                return KeyBindingHelper.registerKeyBinding(mapping);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Unable to create AutoLogin key binding", e);
            }
        }
        throw new IllegalStateException("No supported KeyMapping constructor");
    }

    private static Object miscCategory(Class<?> categoryClass) throws ReflectiveOperationException {
        if (!categoryClass.isRecord()) {
            throw new IllegalStateException("Unsupported key binding category: " + categoryClass.getName());
        }
        RecordComponent[] components = categoryClass.getRecordComponents();
        if (components.length != 1) {
            throw new IllegalStateException("Unexpected key binding category structure");
        }
        for (Field field : categoryClass.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != categoryClass) continue;
            Object value = field.get(null);
            Object id = components[0].getAccessor().invoke(value);
            if ("minecraft:misc".equals(String.valueOf(id))) return value;
        }
        throw new IllegalStateException("Minecraft's miscellaneous key category was not found");
    }
}
