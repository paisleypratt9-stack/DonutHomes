package com.zaylon.donut.homes;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import net.kyori.adventure.title.Title;

public final class DonutHomes extends JavaPlugin implements Listener {
	static final int MAX_HOMES = 5;
	static final int DEFAULT_HOMES = 3;
	static final int DELAY = 5;
	static final String PREFIX = "&b&lHOMES &8» &7";

	static final class Screen implements InventoryHolder {
		final String state;
		Inventory inv;

		Screen(String state) {
			this.state = state;
		}

		@Override
		public Inventory getInventory() {
			return inv;
		}
	}

	private final Map<UUID, Map<Integer, Location>> homes = new HashMap<>();
	private final Map<UUID, BukkitTask> teleporting = new HashMap<>();
	private File dataFile;

	@Override
	public void onEnable() {
		getDataFolder().mkdirs();
		dataFile = new File(getDataFolder(), "homes.yml");
		if (dataFile.exists()) load();
		else importSkript();
		getServer().getPluginManager().registerEvents(this, this);
	}

	@Override
	public void onDisable() {
		save();
	}

	private void load() {
		YamlConfiguration y = YamlConfiguration.loadConfiguration(dataFile);
		for (String u : y.getKeys(false)) {
			ConfigurationSection c = y.getConfigurationSection(u);
			if (c == null) continue;
			Map<Integer, Location> m = new HashMap<>();
			for (String n : c.getKeys(false)) {
				Location l = c.getLocation(n);
				if (l != null) m.put(Integer.parseInt(n), l);
			}
			homes.put(UUID.fromString(u), m);
		}
	}

	private void save() {
		YamlConfiguration y = new YamlConfiguration();
		homes.forEach((u, m) -> m.forEach((n, l) -> y.set(u + "." + n, l)));
		try {
			y.save(dataFile);
		} catch (IOException e) {
			getLogger().warning("Could not save homes: " + e.getMessage());
		}
	}

	private void importSkript() {
		File csv = new File(getDataFolder().getParentFile(), "Skript/variables.csv");
		int count = 0;
		if (csv.isFile()) {
			try {
				for (String line : Files.readAllLines(csv.toPath(), StandardCharsets.UTF_8)) {
					if (!line.startsWith("homes::")) continue;
					String[] f = line.split(", ");
					if (f.length < 3 || !f[1].trim().equals("location")) continue;
					String[] name = f[0].split("::");
					if (name.length != 3) continue;
					Location l = skriptLocation(hex(f[2].trim()));
					if (l == null) continue;
					homes.computeIfAbsent(UUID.fromString(name[1]), k -> new HashMap<>()).put(Integer.parseInt(name[2]), l);
					count++;
				}
			} catch (Exception e) {
				getLogger().warning("Could not import Skript homes: " + e.getMessage());
			}
		}
		getLogger().info("Imported " + count + " homes from Skript.");
		save();
	}

	private static byte[] hex(String s) {
		byte[] b = new byte[s.length() / 2];
		for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
		return b;
	}

	private static int find(byte[] d, String pat) {
		byte[] p = pat.getBytes(StandardCharsets.ISO_8859_1);
		outer:
		for (int i = 0; i + p.length <= d.length; i++) {
			for (int j = 0; j < p.length; j++) if (d[i + j] != p[j]) continue outer;
			return i;
		}
		return -1;
	}

	private static Location skriptLocation(byte[] d) {
		int w = find(d, "\u0004name");
		if (w < 0) return null;
		String world = null;
		for (int i = w + 5; i < Math.min(d.length - 1, w + 12); i++) {
			if ((d[i] & 0xFF) == 0x80) {
				int len = d[i + 1] & 0xFF;
				world = new String(d, i + 2, len, StandardCharsets.UTF_8);
				break;
			}
		}
		World bw = world == null ? null : Bukkit.getWorld(world);
		int xi = find(d, "\u0001x"), yi = find(d, "\u0001y"), zi = find(d, "\u0001z");
		if (bw == null || xi < 0 || yi < 0 || zi < 0) return null;
		double x = ByteBuffer.wrap(d, xi + 3, 8).getDouble();
		double y = ByteBuffer.wrap(d, yi + 3, 8).getDouble();
		double z = ByteBuffer.wrap(d, zi + 3, 8).getDouble();
		int ya = find(d, "\u0003yaw"), pi = find(d, "\u0005pitch");
		float yaw = ya >= 0 ? ByteBuffer.wrap(d, ya + 5, 4).getFloat() : 0;
		float pitch = pi >= 0 ? ByteBuffer.wrap(d, pi + 7, 4).getFloat() : 0;
		return new Location(bw, x, y, z, yaw, pitch);
	}

	private Map<Integer, Location> of(Player p) {
		return homes.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
	}

	private static int limit(Player p) {
		int max = DEFAULT_HOMES;
		for (int i = 1; i <= MAX_HOMES; i++) if (p.hasPermission("homes.limit." + i)) max = Math.max(max, i);
		return max;
	}

	private static String coords(Location l) {
		return "&f" + l.getBlockX() + "&7, &f" + l.getBlockY() + "&7, &f" + l.getBlockZ();
	}

	private void setHome(Player p, int n) {
		if (n > limit(p)) {
			p.sendMessage(Txt.c(PREFIX + "&cHome " + n + " is locked."));
			p.playSound(p.getLocation(), "entity.villager.no", 1, 1);
			return;
		}
		of(p).put(n, p.getLocation());
		save();
		p.sendMessage(Txt.c(PREFIX + "Home &b" + n + " &7set at " + coords(p.getLocation()) + "&7."));
		p.playSound(p.getLocation(), "block.note_block.chime", 1, 1.4f);
	}

	private void delHome(Player p, int n) {
		if (of(p).remove(n) == null) {
			p.sendMessage(Txt.c(PREFIX + "&cYou don't have home " + n + " set."));
			return;
		}
		save();
		p.sendMessage(Txt.c(PREFIX + "Home &b" + n + " &7deleted."));
		p.playSound(p.getLocation(), "entity.item.break", 1, 1);
	}

	private void title(Player p, String big, String small, double seconds) {
		p.showTitle(Title.title(Txt.c(big), Txt.c(small),
			Title.Times.times(java.time.Duration.ofMillis(100), java.time.Duration.ofMillis((long) (seconds * 1000)), java.time.Duration.ofMillis(200))));
	}

	private void cancelTp(Player p, String why) {
		BukkitTask t = teleporting.remove(p.getUniqueId());
		if (t == null) return;
		t.cancel();
		title(p, "&c&lCANCELLED", "&7" + why, 1.5);
		p.playSound(p.getLocation(), "entity.villager.no", 1, 1);
	}

	private void teleport(Player p, int n) {
		Location dest = of(p).get(n);
		if (dest == null) {
			p.sendMessage(Txt.c(PREFIX + "&cYou don't have home " + n + " set."));
			return;
		}
		if (teleporting.containsKey(p.getUniqueId())) {
			p.sendMessage(Txt.c(PREFIX + "&cYou're already teleporting."));
			return;
		}
		if (p.hasPermission("homes.bypass")) {
			p.teleport(dest);
			p.playSound(p.getLocation(), "entity.enderman.teleport", 1, 1);
			p.sendMessage(Txt.c(PREFIX + "Teleported to home &b" + n + "&7."));
			return;
		}
		Location start = p.getLocation();
		int[] step = {0};
		BukkitTask task = Bukkit.getScheduler().runTaskTimer(this, () -> {
			if (!p.isOnline()) {
				BukkitTask t = teleporting.remove(p.getUniqueId());
				if (t != null) t.cancel();
				return;
			}
			if (!p.getWorld().equals(start.getWorld()) || p.getLocation().distance(start) > 0.6) {
				cancelTp(p, "You moved!");
				return;
			}
			if (step[0] >= DELAY) {
				BukkitTask t = teleporting.remove(p.getUniqueId());
				if (t != null) t.cancel();
				p.teleport(dest);
				title(p, "&a&lTELEPORTED", "&7Home &f" + n, 1.5);
				p.playSound(p.getLocation(), "entity.enderman.teleport", 1, 1);
				return;
			}
			step[0]++;
			title(p, "&b&lTELEPORTING", "&7in &f" + (DELAY - step[0] + 1) + "s &8- &7don't move", 1.2);
			p.playSound(p.getLocation(), "block.note_block.pling", 1, 1 + step[0] * 0.15f);
		}, 0, 20);
		teleporting.put(p.getUniqueId(), task);
	}

	private Inventory make(String state, String title) {
		Screen s = new Screen(state);
		s.inv = Bukkit.createInventory(s, 27, Txt.c(title));
		ItemStack fill = Txt.item(Material.BLACK_STAINED_GLASS_PANE, 1, "&r");
		for (int i = 0; i < 27; i++) s.inv.setItem(i, fill);
		return s.inv;
	}

	private void openHomes(Player p) {
		Inventory inv = make("homes", "&8ʜᴏᴍᴇs");
		int lim = limit(p);
		for (int n = 1; n <= MAX_HOMES; n++) {
			Location l = of(p).get(n);
			if (n > lim) {
				inv.setItem(10 + n, Txt.item(Material.BARRIER, 1, "&c&lLOCKED", "&7You need a higher rank", "&7to unlock home &f" + n + "&7."));
				inv.setItem(19 + n, Txt.item(Material.GRAY_STAINED_GLASS_PANE, 1, "&8Locked"));
			} else if (l != null) {
				inv.setItem(10 + n, Txt.item(Material.LIGHT_BLUE_BED, 1, "&b&lHOME " + n, "&7World: &f" + l.getWorld().getName(), "&7Location: " + coords(l), "&r", "&bClick to teleport"));
				inv.setItem(19 + n, Txt.item(Material.BLUE_DYE, 1, "&c&lDELETE", "&7Click to delete home &f" + n));
			} else {
				inv.setItem(10 + n, Txt.item(Material.LIGHT_GRAY_BED, 1, "&7&lNO HOME SET", "&7Home slot &f" + n, "&r", "&aClick to set at your location"));
				inv.setItem(19 + n, Txt.item(Material.GRAY_DYE, 1, "&8No home to delete"));
			}
		}
		p.openInventory(inv);
		p.playSound(p.getLocation(), "block.chest.open", 0.6f, 1.3f);
	}

	private void openConfirm(Player p, int n) {
		Inventory inv = make("confirm:" + n, "&8Delete home " + n + "?");
		inv.setItem(11, Txt.item(Material.LIME_STAINED_GLASS_PANE, 1, "&a&lCONFIRM", "&7Delete home &f" + n + "&7 forever"));
		Location l = of(p).get(n);
		inv.setItem(13, Txt.item(Material.LIGHT_BLUE_BED, 1, "&b&lHOME " + n, "&7Location: " + (l == null ? "&7-" : coords(l))));
		inv.setItem(15, Txt.item(Material.RED_STAINED_GLASS_PANE, 1, "&c&lCANCEL", "&7Go back"));
		p.openInventory(inv);
	}

	private void later(Runnable r) {
		Bukkit.getScheduler().runTask(this, r);
	}

	@EventHandler
	public void onClick(InventoryClickEvent e) {
		if (!(e.getView().getTopInventory().getHolder() instanceof Screen sc) || !(e.getWhoClicked() instanceof Player p)) return;
		e.setCancelled(true);
		if (e.getClickedInventory() != e.getView().getTopInventory()) return;
		int i = e.getSlot();
		if (sc.state.equals("homes")) {
			if (i >= 11 && i <= 10 + MAX_HOMES) {
				int n = i - 10;
				if (n > limit(p)) {
					p.playSound(p.getLocation(), "entity.villager.no", 1, 1);
					return;
				}
				if (of(p).containsKey(n)) {
					later(() -> {
						p.closeInventory();
						teleport(p, n);
					});
				} else {
					setHome(p, n);
					later(() -> openHomes(p));
				}
			} else if (i >= 20 && i <= 19 + MAX_HOMES) {
				int n = i - 19;
				if (of(p).containsKey(n)) later(() -> openConfirm(p, n));
			}
		} else if (sc.state.startsWith("confirm:")) {
			int n = Integer.parseInt(sc.state.substring(8));
			if (i == 11) {
				delHome(p, n);
				later(() -> openHomes(p));
			} else if (i == 15) later(() -> openHomes(p));
		}
	}

	@EventHandler
	public void onDrag(InventoryDragEvent e) {
		if (e.getView().getTopInventory().getHolder() instanceof Screen) e.setCancelled(true);
	}

	@EventHandler
	public void onDamage(EntityDamageEvent e) {
		if (e.getEntity() instanceof Player p && teleporting.containsKey(p.getUniqueId())) cancelTp(p, "You took damage!");
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		BukkitTask t = teleporting.remove(e.getPlayer().getUniqueId());
		if (t != null) t.cancel();
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		if (!(sender instanceof Player p)) return true;
		Integer n = null;
		if (args.length > 0) {
			try {
				n = Integer.parseInt(args[0]);
			} catch (NumberFormatException e) {
				return false;
			}
		}
		switch (cmd.getName()) {
			case "home" -> {
				if (n != null) teleport(p, n);
				else openHomes(p);
			}
			case "sethome" -> {
				int h = n == null ? 1 : n;
				if (h < 1 || h > MAX_HOMES) {
					p.sendMessage(Txt.c(PREFIX + "&cPick a home from 1 to " + MAX_HOMES + "."));
					return true;
				}
				setHome(p, h);
			}
			case "delhome" -> {
				if (n == null) return false;
				delHome(p, n);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	@Override
	public java.util.List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
		if (args.length == 1) {
			Set<String> out = new HashSet<>();
			for (int i = 1; i <= MAX_HOMES; i++) out.add(String.valueOf(i));
			return out.stream().sorted().toList();
		}
		return java.util.List.of();
	}
}
