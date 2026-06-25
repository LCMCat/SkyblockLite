package com.skyblocklite.route;

public class RouteNode {

    public final double x, z;

    public RouteNode(double x, double z) {
        this.x = x;
        this.z = z;
    }

    @Override
    public String toString() {
        return "(" + x + ", " + z + ")";
    }
}
