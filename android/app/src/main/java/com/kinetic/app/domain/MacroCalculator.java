package com.kinetic.app.domain;

public final class MacroCalculator {

    public enum Gender { MALE, FEMALE }
    public enum ActivityLevel {
        SEDENTARY(1.2), LIGHT(1.375), MODERATE(1.55), ACTIVE(1.725), ATHLETE(1.9);
        final double multiplier;
        ActivityLevel(double multiplier) { this.multiplier = multiplier; }
    }
    public enum Goal {
        CUT(-500, 2.0), MAINTAIN(0, 1.7), BULK(300, 1.8);
        final int delta;
        final double proteinPerKg;
        Goal(int delta, double proteinPerKg) {
            this.delta = delta;
            this.proteinPerKg = proteinPerKg;
        }
    }

    public static final class Targets {
        public final int bmr;
        public final int tdee;
        public final int calories;
        public final int proteinG;
        public final int carbsG;
        public final int fatG;
        public final int waterMl;

        public Targets(int bmr, int tdee, int calories, int proteinG, int carbsG, int fatG, int waterMl) {
            this.bmr = bmr;
            this.tdee = tdee;
            this.calories = calories;
            this.proteinG = proteinG;
            this.carbsG = carbsG;
            this.fatG = fatG;
            this.waterMl = waterMl;
        }
    }

    private MacroCalculator() {}

    public static Targets calculate(
            Gender gender,
            int age,
            double weightKg,
            double heightCm,
            ActivityLevel activity,
            Goal goal
    ) {
        double bmrRaw = 10.0 * weightKg + 6.25 * heightCm - 5.0 * age + (gender == Gender.MALE ? 5.0 : -161.0);
        int tdee = (int) Math.round(bmrRaw * activity.multiplier);
        int floor = gender == Gender.MALE ? 1500 : 1200;
        int calories = Math.max(floor, tdee + goal.delta);
        int proteinG = (int) Math.round(weightKg * goal.proteinPerKg);
        int fatG = (int) Math.round((calories * 0.25) / 9.0);
        int carbsG = (int) Math.round(Math.max(0, calories - proteinG * 4 - fatG * 9) / 4.0);
        int waterMl = (int) Math.round(weightKg * 35.0);
        return new Targets((int) Math.round(bmrRaw), tdee, calories, proteinG, carbsG, fatG, waterMl);
    }
}
