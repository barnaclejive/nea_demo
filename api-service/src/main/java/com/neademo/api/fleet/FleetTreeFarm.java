package com.neademo.api.fleet;

import java.util.List;

import com.neademo.api.common.Status;

/** A farm and its turbines with their statuses, for the drill-down's navigation tree. */
public record FleetTreeFarm(String code, String name, Status status, List<TurbineNode> turbines) {

    public record TurbineNode(String code, Status status) {
    }
}
