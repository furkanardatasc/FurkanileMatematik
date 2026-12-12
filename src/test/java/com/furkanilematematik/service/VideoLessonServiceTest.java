package com.furkanilematematik.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VideoLessonServiceTest {

    @Test
    void codeAcceptsSpacesAndRejectsWrongLength() {
        assertThat(VideoLessonService.normalizeCode(" 482 913 ")).isEqualTo("482913");
        assertThatThrownBy(() -> VideoLessonService.normalizeCode("12345")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> VideoLessonService.normalizeCode(null)).isInstanceOf(BusinessException.class);
    }
}
