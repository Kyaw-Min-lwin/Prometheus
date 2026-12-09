package com.kyawminlwin.prometheus;

import org.json.JSONException;

import java.io.IOException;

interface VerificationProvider {
    String requestBody(PlanStore.ScheduledTask claim) throws JSONException;

    ClaimDecision verify(String body, PlanStore.ScheduledTask claim) throws IOException, JSONException;
}
