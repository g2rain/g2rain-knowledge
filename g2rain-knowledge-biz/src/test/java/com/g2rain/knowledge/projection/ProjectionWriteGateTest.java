package com.g2rain.knowledge.projection;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectionWriteGateTest {

    @Test
    void rejectsStaleProjectionVersion() {
        assertTrue(ProjectionWriteGate.rejectStaleProjection(11L, 10L));
        assertFalse(ProjectionWriteGate.allowProjectionWrite(11L, 10L));
    }

    @Test
    void allowsEqualOrNewerProjection() {
        assertTrue(ProjectionWriteGate.allowProjectionWrite(10L, 10L));
        assertTrue(ProjectionWriteGate.allowProjectionWrite(10L, 11L));
        assertTrue(ProjectionWriteGate.allowProjectionWrite(null, 1L));
    }

    @Test
    void annotationGenerationIsIndependent() {
        assertTrue(ProjectionWriteGate.allowAnnotationWrite(2L, 3L));
        assertFalse(ProjectionWriteGate.allowAnnotationWrite(5L, 4L));
    }
}
