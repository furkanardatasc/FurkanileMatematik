package com.furkanilematematik.service;

import com.furkanilematematik.domain.TimeLabels;

import java.time.LocalTime;

/** Haftalık programda boş bir ders saati: "Salı 17:00–18:00". */
public class WeeklySlot {

    private final int dayOfWeek;
    private final LocalTime start;
    private final LocalTime end;

    public WeeklySlot(int dayOfWeek, LocalTime start, LocalTime end) {
        this.dayOfWeek = dayOfWeek;
        this.start = start;
        this.end = end;
    }

    public String getStartLabel() {
        return TimeLabels.hour(start);
    }

    public String getTimeLabel() {
        return TimeLabels.hour(start) + "–" + TimeLabels.hour(end);
    }

    public String getDayLabel() {
        return TimeLabels.dayName(dayOfWeek);
    }

    public int getDayOfWeek() {
        return dayOfWeek;
    }

    public LocalTime getStart() {
        return start;
    }

    public LocalTime getEnd() {
        return end;
    }
}
