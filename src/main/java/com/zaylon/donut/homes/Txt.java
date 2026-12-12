package com.zaylon.donut.homes;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

public final class Txt {
	private static final LegacyComponentSerializer L = LegacyComponentSerializer.builder().character('&').hexColors().build();

	private Txt() {}

	public static Component c(String s) {
		return L.deserialize(s).decoration(TextDecoration.ITALIC, false);
	}

	public static List<Component> lore(String... lines) {
		List<Component> out = new ArrayList<>();
		for (String l : lines) out.add(c(l));
		return out;
	}

	public static ItemStack item(Material m, int amount, String name, String... lore) {
		ItemStack it = new ItemStack(m, Math.max(1, amount));
		return named(it, name, lore);
	}

	public static ItemStack named(ItemStack it, String name, String... lore) {
		ItemMeta meta = it.getItemMeta();
		if (name != null) meta.displayName(c(name));
		if (lore.length > 0) meta.lore(lore(lore));
		it.setItemMeta(meta);
		return it;
	}

	private static final String FROM = "abcdefghijklmnopqrstuvwxyz";
	private static final String[] TO = {"ᴀ", "ʙ", "ᴄ", "ᴅ", "ᴇ", "ꜰ", "ɢ", "ʜ", "ɪ", "ᴊ", "ᴋ", "ʟ", "ᴍ", "ɴ", "ᴏ", "ᴘ", "ǫ", "ʀ", "ꜱ", "ᴛ", "ᴜ", "ᴠ", "ᴡ", "x", "ʏ", "ᴢ"};

	public static String sc(String t) {
		StringBuilder b = new StringBuilder();
		for (char ch : t.toLowerCase().toCharArray()) {
			int i = FROM.indexOf(ch);
			b.append(i >= 0 ? TO[i] : String.valueOf(ch));
		}
		return b.toString();
	}

	public static String num(double d) {
		if (d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
		String s = String.format(java.util.Locale.ROOT, "%.2f", d);
		s = s.replaceAll("0+$", "");
		return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
	}

	public static String money(double n) {
		if (n >= 1_000_000_000) return "$" + num(Math.round(n / 100_000_000) / 10.0) + "B";
		if (n >= 1_000_000) return "$" + num(Math.round(n / 100_000) / 10.0) + "M";
		if (n >= 1_000) return "$" + num(Math.round(n / 100) / 10.0) + "K";
		return "$" + num(Math.round(n * 100) / 100.0);
	}

	public static double parseAmount(String t) {
		t = t.toLowerCase().replace(",", "").replace("$", "");
		double mult = 1;
		if (t.endsWith("k")) mult = 1e3;
		else if (t.endsWith("m")) mult = 1e6;
		else if (t.endsWith("b")) mult = 1e9;
		if (mult > 1) t = t.substring(0, t.length() - 1);
		try {
			double n = Double.parseDouble(t);
			return n < 0 || Double.isNaN(n) || Double.isInfinite(n) ? -1 : n * mult;
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}
