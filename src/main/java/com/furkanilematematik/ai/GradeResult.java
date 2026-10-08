package com.furkanilematematik.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Yapay zekanın bir açık uçlu cevap için kararı. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GradeResult(int index, boolean correct, String feedback) {
}
