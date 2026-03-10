package me.execute.advancedfriends.utils;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Fluent builder for {@link ItemStack} objects.
 *
 * Example:
 * <pre>{@code
 *   ItemStack item = new ItemBuilder(Material.DIAMOND_SWORD)
 *       .name("&bMy Sword")
 *       .lore("&7Line 1", "&7Line 2")
 *       .glow()
 *       .build();
 * }</pre>
 */
public class ItemBuilder {

    private final ItemStack item;
    private final ItemMeta  meta;

    public ItemBuilder(Material material) {
        this(new ItemStack(material));
    }

    public ItemBuilder(ItemStack item) {
        this.item = item.clone();
        this.meta = this.item.getItemMeta();
    }

    // -----------------------------------------------
    // Builders
    // -----------------------------------------------

    public ItemBuilder name(String name) {
        if (meta != null) meta.setDisplayName(ChatUtil.colorize(name));
        return this;
    }

    public ItemBuilder lore(String... lines) {
        if (meta == null) return this;
        List<String> lore = Arrays.stream(lines)
                .map(ChatUtil::colorize)
                .collect(Collectors.toCollection(ArrayList::new));
        meta.setLore(lore);
        return this;
    }

    public ItemBuilder lore(List<String> lines) {
        return lore(lines.toArray(new String[0]));
    }

    public ItemBuilder amount(int amount) {
        item.setAmount(amount);
        return this;
    }

    public ItemBuilder glow() {
        if (meta == null) return this;
        meta.addEnchant(Enchantment.DURABILITY, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        return this;
    }

    public ItemBuilder hideFlags() {
        if (meta != null) meta.addItemFlags(ItemFlag.values());
        return this;
    }

    /**
     * Builds the final {@link ItemStack}.
     */
    public ItemStack build() {
        if (meta != null) item.setItemMeta(meta);
        return item;
    }


}