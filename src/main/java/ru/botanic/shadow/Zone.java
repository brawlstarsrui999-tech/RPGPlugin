package ru.botanic.shadow;

import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Ориентированная область. Снимок не зависит от последующих поворотов владельца. */
final class Zone {
    final Vector center, forward, side, up;
    final double length, width, height;
    private final BoundingBox bounds;

    Zone(Vector origin, Vector direction, double offset, double length, double width, double height) {
        this.forward = direction.clone().normalize();
        this.side = new Vector(-forward.getZ(), 0, forward.getX());
        if (side.lengthSquared() < 1e-10) side.setX(1);
        side.normalize();
        this.up = side.getCrossProduct(forward).normalize();
        this.length = length;
        this.width = width;
        this.height = height;
        center = origin.clone().add(forward.clone().multiply(offset + length / 2));
        bounds = BoundingBox.of(center,
                radius(forward.getX(), side.getX(), up.getX()),
                radius(forward.getY(), side.getY(), up.getY()),
                radius(forward.getZ(), side.getZ(), up.getZ()));
    }

    Vector point(double ahead, double across, double vertical) {
        return center.clone().add(forward.clone().multiply(ahead))
                .add(side.clone().multiply(across)).add(up.clone().multiply(vertical));
    }

    private static double extent(Vector axis, Vector half) {
        return Math.abs(axis.getX() * half.getX()) + Math.abs(axis.getY() * half.getY())
                + Math.abs(axis.getZ() * half.getZ());
    }

    private double radius(double f, double s, double u) {
        return (Math.abs(f) * length + Math.abs(s) * width + Math.abs(u) * height) / 2;
    }

    BoundingBox bounds() { return bounds; }

    boolean hits(BoundingBox box) {
        if (!bounds().overlaps(box)) return false;
        Vector delta = box.getCenter().subtract(center);
        Vector half = new Vector(box.getWidthX(), box.getHeight(), box.getWidthZ()).multiply(.5);
        return Math.abs(delta.dot(forward)) <= length / 2 + extent(forward, half)
                && Math.abs(delta.dot(side)) <= width / 2 + extent(side, half)
                && Math.abs(delta.dot(up)) <= height / 2 + extent(up, half);
    }
}
