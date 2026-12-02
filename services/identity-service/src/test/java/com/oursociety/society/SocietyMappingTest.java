package com.oursociety.society;

import jakarta.persistence.Column;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SocietyMappingTest {
    @Test
    void pinCodeColumnMatchesTheFlywayV1Width() throws NoSuchFieldException {
        Column column = Society.class.getDeclaredField("pinCode").getAnnotation(Column.class);
        assertThat(column.name()).isEqualTo("pin_code");
        assertThat(column.length()).isEqualTo(32);
    }
}
