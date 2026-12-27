package io.github.miguelsilvaporto.sccport.sky;

import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;

/**
 * Balance values of the sky package (Super Cool Calculator 1.7.3 SccServerConfig defaults).
 * World power on/off stays in the existing controller config, so the controller command and
 * config file keep working. Defaults are constants until a server config file is added.
 */
public final class SkyConfig {

    public static final int DEFAULT_HARVEST_SPEED = 100;
    public static final int DEFAULT_HARVEST_ENERGY = 100;
    public static final int DEFAULT_PHOTON_OUTPUT = 100;
    public static final int DEFAULT_PHOTON_RANGE = 16;
    public static final boolean DEFAULT_CONJUNCTIONS = true;
    public static final boolean DEFAULT_NO_SKY = false;
    public static final int DEFAULT_NO_SKY_COST = 200;
    public static final int DEFAULT_SURVEY_BONUS = 150;
    public static final int DEFAULT_BIG_HARVESTER_MATTER = 400;
    public static final int DEFAULT_HUGE_HARVESTER_MATTER = 1200;
    public static final int DEFAULT_BIG_HARVESTER_PHOTONS = 800;
    public static final int DEFAULT_HUGE_HARVESTER_PHOTONS = 2500;
    public static final int ORBITAL_FE = 250000;

    private static int harvestSpeed = DEFAULT_HARVEST_SPEED;
    private static int harvestEnergy = DEFAULT_HARVEST_ENERGY;
    private static int photonOutput = DEFAULT_PHOTON_OUTPUT;
    private static int photonRange = DEFAULT_PHOTON_RANGE;
    private static boolean conjunctions = DEFAULT_CONJUNCTIONS;
    private static boolean noSkyAllowed = DEFAULT_NO_SKY;
    private static int noSkyCost = DEFAULT_NO_SKY_COST;
    private static int surveyBonus = DEFAULT_SURVEY_BONUS;
    private static int bigHarvesterMatter = DEFAULT_BIG_HARVESTER_MATTER;
    private static int hugeHarvesterMatter = DEFAULT_HUGE_HARVESTER_MATTER;
    private static int bigHarvesterPhotons = DEFAULT_BIG_HARVESTER_PHOTONS;
    private static int hugeHarvesterPhotons = DEFAULT_HUGE_HARVESTER_PHOTONS;

    private SkyConfig() {}

    public static boolean power() {
        return ControllerConfig.get()
            .power();
    }

    public static int harvestSpeed() {
        return harvestSpeed;
    }

    public static void setHarvestSpeed(int value) {
        harvestSpeed = Math.max(0, value);
    }

    public static int harvestEnergy() {
        return harvestEnergy;
    }

    public static void setHarvestEnergy(int value) {
        harvestEnergy = Math.max(0, value);
    }

    public static int photonOutput() {
        return photonOutput;
    }

    public static void setPhotonOutput(int value) {
        photonOutput = Math.max(0, value);
    }

    public static int photonRange() {
        return photonRange;
    }

    public static void setPhotonRange(int value) {
        photonRange = Math.max(0, value);
    }

    public static boolean conjunctions() {
        return conjunctions;
    }

    public static void setConjunctions(boolean value) {
        conjunctions = value;
    }

    public static boolean noSkyAllowed() {
        return noSkyAllowed;
    }

    public static void setNoSkyAllowed(boolean value) {
        noSkyAllowed = value;
    }

    public static int noSkyCost() {
        return noSkyCost;
    }

    public static void setNoSkyCost(int value) {
        noSkyCost = Math.max(0, value);
    }

    public static int surveyBonus() {
        return surveyBonus;
    }

    public static void setSurveyBonus(int value) {
        surveyBonus = Math.max(100, value);
    }

    public static int bigHarvesterMatter() {
        return bigHarvesterMatter;
    }

    public static void setBigHarvesterMatter(int value) {
        bigHarvesterMatter = Math.max(0, value);
    }

    public static int hugeHarvesterMatter() {
        return hugeHarvesterMatter;
    }

    public static void setHugeHarvesterMatter(int value) {
        hugeHarvesterMatter = Math.max(0, value);
    }

    public static int bigHarvesterPhotons() {
        return bigHarvesterPhotons;
    }

    public static void setBigHarvesterPhotons(int value) {
        bigHarvesterPhotons = Math.max(0, value);
    }

    public static int hugeHarvesterPhotons() {
        return hugeHarvesterPhotons;
    }

    public static void setHugeHarvesterPhotons(int value) {
        hugeHarvesterPhotons = Math.max(0, value);
    }

    public static void reset() {
        harvestSpeed = DEFAULT_HARVEST_SPEED;
        harvestEnergy = DEFAULT_HARVEST_ENERGY;
        photonOutput = DEFAULT_PHOTON_OUTPUT;
        photonRange = DEFAULT_PHOTON_RANGE;
        conjunctions = DEFAULT_CONJUNCTIONS;
        noSkyAllowed = DEFAULT_NO_SKY;
        noSkyCost = DEFAULT_NO_SKY_COST;
        surveyBonus = DEFAULT_SURVEY_BONUS;
        bigHarvesterMatter = DEFAULT_BIG_HARVESTER_MATTER;
        hugeHarvesterMatter = DEFAULT_HUGE_HARVESTER_MATTER;
        bigHarvesterPhotons = DEFAULT_BIG_HARVESTER_PHOTONS;
        hugeHarvesterPhotons = DEFAULT_HUGE_HARVESTER_PHOTONS;
    }
}
