package com.neademo.web.farm;

import com.neademo.web.api.ApiException;
import com.neademo.web.fleet.FleetApi;
import com.neademo.web.shell.TimeRange;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** The farm comparison at "/farms": one table row per farm. Sorting is done in the browser (farms.js). */
@Controller
public class FarmsController {

    private static final Logger log = LoggerFactory.getLogger(FarmsController.class);

    private final FleetApi fleetApi;

    public FarmsController(FleetApi fleetApi) {
        this.fleetApi = fleetApi;
    }

    @GetMapping("/farms")
    public String farms(TimeRange range, Model model) {
        try {
            model.addAttribute("farms", fleetApi.farms(range));
        } catch (ApiException e) {
            log.warn("Farm comparison could not be loaded: {}", e.getMessage());
            model.addAttribute("loadFailed", true);
        }
        return "farms";
    }
}
