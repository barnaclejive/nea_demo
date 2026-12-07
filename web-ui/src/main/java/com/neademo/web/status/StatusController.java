package com.neademo.web.status;

import com.neademo.web.api.ApiClient;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Connectivity check: is the website talking to the API, and the API to its database? */
@Controller
public class StatusController {

    private final ApiClient api;

    public StatusController(ApiClient api) {
        this.api = api;
    }

    @GetMapping("/status")
    public String status(Model model) {
        model.addAttribute("apiStatus", api.status());
        return "status";
    }
}
