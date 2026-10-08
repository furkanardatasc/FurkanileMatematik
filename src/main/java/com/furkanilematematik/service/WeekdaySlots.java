package com.furkanilematematik.service;

import com.furkanilematematik.domain.TimeLabels;

import java.util.List;

/** Haftanın bir gününün boş ders saatleri. */
public class WeekdaySlots {

    private final int dayOfWeek;
    private final List<WeeklySlot> slots;

    public WeekdaySlots(int dayOfWeek, List<WeeklySlot> slots) {
        this.dayOfWeek = dayOfWeek;
        this.slots = slots;
    }

    public String getLabel() {
        return TimeLabels.dayName(dayOfWeek);
    }

    public int getDayOfWeek() {
        return dayOfWeek;
    }

    public List<WeeklySlot> getSlots() {
        return slots;
    }
}
