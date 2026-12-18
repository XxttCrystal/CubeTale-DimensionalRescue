package com.xxttcrystal.cube_tale_dimensional_rescue.roll;

/** Transient receipt on the player's FoodData. Never saved or sent to the client. */
public interface RollCost {
    void rescue$recordRoll(float paid);
    void rescue$refundRoll();
}
