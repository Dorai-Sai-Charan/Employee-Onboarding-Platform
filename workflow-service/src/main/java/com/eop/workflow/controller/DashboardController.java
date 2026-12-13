package com.eop.workflow.controller;

import com.eop.workflow.dto.DashboardSummaryResponse;
import com.eop.workflow.security.AuthenticatedUser;
import com.eop.workflow.service.DashboardService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    public DashboardSummaryResponse summary(@AuthenticationPrincipal AuthenticatedUser actor) {
        return dashboardService.summaryFor(actor);
    }

}
