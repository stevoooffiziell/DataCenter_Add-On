package de.f4ked.data_center_addon.core;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * A message to an account: something the player should know (a contract ended, a goal reached, reputation
 * lost). Shown in the Control Center's list instead of in chat.
 *
 * @param day  epoch day of the in-world calendar it happened on
 * @param key  translation key
 * @param args the translation's arguments, already as text
 */
public record Notice(long day, String key, List<String> args) {
    /** The text; arguments that are text keys of the add-on are translated too. */
    public Component text() {
        Object[] parts = args.stream()
                .map(a -> a.startsWith("data_center_addon.") ? (Object) Component.translatable(a) : a)
                .toArray();
        return Component.translatable(key, parts);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("day", day);
        tag.putString("key", key);
        ListTag list = new ListTag();
        for (String arg : args) {
            list.add(StringTag.valueOf(arg));
        }
        tag.put("args", list);
        return tag;
    }

    static Notice load(CompoundTag tag) {
        List<String> args = new ArrayList<>();
        for (Tag arg : tag.getList("args", Tag.TAG_STRING)) {
            args.add(arg.getAsString());
        }
        return new Notice(tag.getLong("day"), tag.getString("key"), List.copyOf(args));
    }
}
