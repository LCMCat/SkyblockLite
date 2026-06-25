package com.skyblocklite.route;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Route {

    private final String name;
    private final RouteMode mode;
    private final List<RouteNode> nodes = new ArrayList<>();

    public Route(String name, RouteMode mode) {
        this.name = name;
        this.mode = mode;
    }

    public String getName() { return name; }
    public RouteMode getMode() { return mode; }

    public List<RouteNode> getNodes() { return nodes; }
    public List<RouteNode> getView() { return Collections.unmodifiableList(nodes); }

    public int size() { return nodes.size(); }
    public RouteNode get(int index) { return nodes.get(index); }

    public void set(int index, RouteNode node) {
        nodes.set(index, node);
    }

    public void add(RouteNode node) {
        nodes.add(node);
    }

    public void insert(int index, RouteNode node) {
        nodes.add(index, node);
    }

    public RouteNode remove(int index) {
        return nodes.remove(index);
    }

    public void clear() {
        nodes.clear();
    }
}
