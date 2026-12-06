package com.neademo.web.home;

import com.neademo.web.api.ApiClient;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    private final ApiClient api;

    public HomeController(ApiClient api) {
        this.api = api;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("apiStatus", api.status());
        return "home";
    }
}
