package com.skyblocklite.route;

public class RouteNode {

    public final double x, y, z;

    public RouteNode(double x, double z) {
        this(x, 0.0, z);
    }

    public RouteNode(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public String toString() {
        return "(" + x + ", " + y + ", " + z + ")";
    }
}
