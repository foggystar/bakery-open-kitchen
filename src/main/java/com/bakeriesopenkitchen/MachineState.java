package com.bakeriesopenkitchen;

/**
 * Two things each machine remembers between ticks, neither saved: how long its door (the blender: its arm) stays open
 * after a hand was in it, and one flag of its own (the oven: was lit last tick; the fermentation box: held dough that was
 * just right last tick). Implemented by the mixins on Bakeries' block entities.
 */
public interface MachineState {
    int openKitchen$doorTicks();
    void openKitchen$doorTicks(int ticks);
    boolean openKitchen$flag();
    void openKitchen$flag(boolean flag);
}
