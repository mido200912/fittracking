package com.kinetic.app

import com.kinetic.app.domain.MacroCalculator
import com.kinetic.app.domain.MacroCalculator.ActivityLevel
import com.kinetic.app.domain.MacroCalculator.Gender
import com.kinetic.app.domain.MacroCalculator.Goal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MacroCalculatorTest {

    @Test
    fun cutCaloriesAndProteinRecalculateOnWeightAndHeightChanges() {
        val base = MacroCalculator.calculate(Gender.MALE, 26, 75.0, 175.0, ActivityLevel.MODERATE, Goal.CUT)
        val heavier = MacroCalculator.calculate(Gender.MALE, 26, 90.0, 175.0, ActivityLevel.MODERATE, Goal.CUT)
        val taller = MacroCalculator.calculate(Gender.MALE, 26, 75.0, 190.0, ActivityLevel.MODERATE, Goal.CUT)

        assertTrue("Increasing weight must increase cut calories", heavier.calories > base.calories)
        assertTrue("Increasing weight must increase cut protein", heavier.proteinG > base.proteinG)
        assertTrue("Increasing height must increase cut calories", taller.calories > base.calories)
        assertEquals("Cut protein should be ~2g/kg", 180, heavier.proteinG)
    }

    @Test
    fun goalAndActivityChangesUpdateTargetsProperly() {
        val cut = MacroCalculator.calculate(Gender.MALE, 25, 80.0, 180.0, ActivityLevel.MODERATE, Goal.CUT)
        val maintain = MacroCalculator.calculate(Gender.MALE, 25, 80.0, 180.0, ActivityLevel.MODERATE, Goal.MAINTAIN)
        val bulk = MacroCalculator.calculate(Gender.MALE, 25, 80.0, 180.0, ActivityLevel.MODERATE, Goal.BULK)
        val athleteCut = MacroCalculator.calculate(Gender.MALE, 25, 80.0, 180.0, ActivityLevel.ATHLETE, Goal.CUT)

        assertEquals(maintain.calories - 500, cut.calories)
        assertEquals(maintain.calories + 300, bulk.calories)
        assertTrue(athleteCut.calories > cut.calories)
    }

    @Test
    fun safetyCalorieFloorsAreRespected() {
        val maleFloor = MacroCalculator.calculate(Gender.MALE, 50, 45.0, 150.0, ActivityLevel.SEDENTARY, Goal.CUT)
        val femaleFloor = MacroCalculator.calculate(Gender.FEMALE, 50, 42.0, 148.0, ActivityLevel.SEDENTARY, Goal.CUT)

        assertEquals(1500, maleFloor.calories)
        assertEquals(1200, femaleFloor.calories)
    }
}
