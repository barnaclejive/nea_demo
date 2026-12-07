package com.neademo.web.shell;

import java.time.Instant;

import com.neademo.web.api.ApiClient;
import com.neademo.web.api.ApiException;
import com.neademo.web.api.DataProxyController;
import com.neademo.web.api.FleetStatus;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.ModelAndView;

/**
 * What every page gets without asking. Before each page controller runs, this adds to the model:
 *
 * - {@code fleetStatus}: how far the data runs and how many turbines report (filter bar);
 * - {@code timeRange}: the range chosen in the URL, resolved once per request;
 * - {@code currentPath}: the request path, for highlighting the current navigation link;
 * - {@code help}: the {@link HelpText} explanations, for the help markers.
 *
 * It also turns an uncaught {@link ApiException} into a friendly page.
 */
@ControllerAdvice
public class ShellAdvice {

    public static final String TIME_RANGE = "timeRange";
    public static final String FLEET_STATUS = "fleetStatus";

    private static final Logger log = LoggerFactory.getLogger(ShellAdvice.class);
    private static final HelpText HELP_TEXT = new HelpText();

    private final ApiClient api;

    public ShellAdvice(ApiClient api) {
        this.api = api;
    }

    @ModelAttribute
    void addShellAttributes(HttpServletRequest request, Model model) {
        if (request.getRequestURI().startsWith(DataProxyController.PREFIX)) {
            return; // data requests render no page, so spare them the extra API call
        }
        FleetStatus fleetStatus = api.fleetStatus();
        if (fleetStatus == null) { // only a mocked ApiClient in a test returns null
            fleetStatus = FleetStatus.unavailable();
        }
        model.addAttribute(FLEET_STATUS, fleetStatus);
        model.addAttribute(TIME_RANGE, timeRange(request, fleetStatus.dataThrough()));
        model.addAttribute("currentPath", request.getRequestURI());
        model.addAttribute("help", HELP_TEXT);
    }

    /**
     * A page that lets an API failure escape gets the shell with a message instead of a
     * stack trace: "not found" for an unknown farm or turbine, "unavailable" otherwise.
     */
    @ExceptionHandler(ApiException.class)
    ModelAndView apiFailed(ApiException e, HttpServletRequest request) {
        log.warn("{} failed: {}", request.getRequestURI(), e.getMessage());
        ModelAndView page = new ModelAndView("api-error");
        page.setStatus(e.notFound() ? HttpStatus.NOT_FOUND : HttpStatus.SERVICE_UNAVAILABLE);
        page.addObject("notFound", e.notFound());
        // No second API call here: the navigation links only need the range's query string.
        page.addObject(TIME_RANGE, timeRange(request, null));
        page.addObject("currentPath", request.getRequestURI());
        return page;
    }

    private static TimeRange timeRange(HttpServletRequest request, Instant dataThrough) {
        return TimeRange.resolve(request.getParameter("range"), request.getParameter("from"),
                request.getParameter("to"), dataThrough, Instant.now());
    }
}
