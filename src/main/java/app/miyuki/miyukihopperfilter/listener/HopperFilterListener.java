package app.miyuki.miyukihopperfilter.listener;

import app.miyuki.miyukihopperfilter.MiyukiHopperFilter;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Rotation;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemFrame;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.util.BoundingBox;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.Predicate;

public class HopperFilterListener implements Listener {

    private static final Set<Rotation> BLACKLIST_ROTATIONS = EnumSet.of(
            Rotation.CLOCKWISE_135,
            Rotation.CLOCKWISE_45,
            Rotation.COUNTER_CLOCKWISE_45,
            Rotation.FLIPPED_45
    );

    private static final Predicate<Entity> IS_ITEM_FRAME = entity -> entity.getType() == EntityType.ITEM_FRAME;

    private static final double FRAME_REACH = 0.1;

    private enum FilterResult {
        NO_FILTER, ALLOWED, DENIED
    }

    private final boolean blacklistModeEnabled;

    private final boolean whitelistModeEnabled;

    private final boolean chestFilterEnabled;

    public HopperFilterListener(MiyukiHopperFilter plugin) {
        var config = plugin.getConfig();
        blacklistModeEnabled = config.getBoolean("modes.blacklist");
        whitelistModeEnabled = config.getBoolean("modes.whitelist");
        chestFilterEnabled = config.getBoolean("chest-filter");
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onHopperItemMove(InventoryMoveItemEvent event) {
        if (event.getSource().getType() != InventoryType.HOPPER)
            return;

        var destination = event.getDestination();
        var destinationType = destination.getType();
        if (destinationType != InventoryType.HOPPER && !(chestFilterEnabled && destinationType == InventoryType.CHEST))
            return;

        var result = destination instanceof DoubleChestInventory doubleChest
                ? filterDoubleChest(event, doubleChest)
                : filter(event, destination.getLocation());

        if (result == FilterResult.DENIED)
            event.setCancelled(true);
    }

    private FilterResult filterDoubleChest(InventoryMoveItemEvent event, DoubleChestInventory doubleChest) {
        var right = filter(event, doubleChest.getRightSide().getLocation());
        if (right == FilterResult.ALLOWED)
            return right;

        var left = filter(event, doubleChest.getLeftSide().getLocation());
        return left == FilterResult.NO_FILTER ? right : left;
    }

    private FilterResult filter(InventoryMoveItemEvent event, Location location) {
        if (location == null)
            return FilterResult.NO_FILTER;

        var target = location.getBlock();
        if (!isFilterable(target.getType()))
            return FilterResult.NO_FILTER;

        Material itemType = null;

        for (var entity : target.getWorld().getNearbyEntities(getSearchBox(target), IS_ITEM_FRAME)) {
            var itemFrame = (ItemFrame) entity;
            if (!isAttachedTo(itemFrame, target))
                continue;

            var filterType = itemFrame.getItem().getType();
            if (filterType.isAir())
                continue;

            if (itemType == null)
                itemType = event.getItem().getType();

            if (canPass(itemType, filterType, itemFrame.getRotation()))
                return FilterResult.ALLOWED;
        }

        return itemType == null ? FilterResult.NO_FILTER : FilterResult.DENIED;
    }

    private boolean canPass(Material itemType, Material filterType, Rotation rotation) {
        if (whitelistModeEnabled && !BLACKLIST_ROTATIONS.contains(rotation))
            return filterType == itemType;

        return blacklistModeEnabled && filterType != itemType;
    }

    private boolean isFilterable(Material type) {
        return type == Material.HOPPER
                || chestFilterEnabled && (type == Material.CHEST || type == Material.TRAPPED_CHEST);
    }

    private static boolean isAttachedTo(ItemFrame itemFrame, Block target) {
        return itemFrame.getLocation().getBlock().getRelative(itemFrame.getAttachedFace()).equals(target);
    }

    private static BoundingBox getSearchBox(Block target) {
        int x = target.getX();
        int y = target.getY();
        int z = target.getZ();

        return new BoundingBox(
                x - FRAME_REACH, y - FRAME_REACH, z - FRAME_REACH,
                x + 1 + FRAME_REACH, y + 1, z + 1 + FRAME_REACH
        );
    }

}
