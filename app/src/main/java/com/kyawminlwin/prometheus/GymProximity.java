package com.kyawminlwin.prometheus;

final class GymProximity {
    static final float RADIUS_METRES = 150;
    static final float MAX_ACCURACY_METRES = 50;

    enum Result { NEAR, FAR, UNCERTAIN }

    private GymProximity() {}

    static Result assess(float distance, float accuracy, float anchorAccuracy) {
        if (!Float.isFinite(distance) || distance < 0 || !usable(accuracy) || !usable(anchorAccuracy)) {
            return Result.UNCERTAIN;
        }
        float uncertainty = accuracy + anchorAccuracy;
        if (distance + uncertainty <= RADIUS_METRES) {
            return Result.NEAR;
        }
        return Math.max(0, distance - uncertainty) > RADIUS_METRES ? Result.FAR : Result.UNCERTAIN;
    }

    static boolean usable(float accuracy) {
        return Float.isFinite(accuracy) && accuracy > 0 && accuracy <= MAX_ACCURACY_METRES;
    }
}
