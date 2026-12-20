package com.g2rain.knowledge.projection;

/**
 * ES/投影写入版本门禁：拒绝更低 projection_version 或 annotation_generation 覆盖更高版本。
 * 投影元数据与标注摘要分区比较，互不误盖。
 */
public final class ProjectionWriteGate {

    private ProjectionWriteGate() {
    }

    public static boolean allowProjectionWrite(Long storedProjectionVersion, long incomingProjectionVersion) {
        long stored = storedProjectionVersion == null ? 0L : storedProjectionVersion;
        return incomingProjectionVersion >= stored;
    }

    public static boolean allowAnnotationWrite(Long storedAnnotationGeneration, long incomingAnnotationGeneration) {
        long stored = storedAnnotationGeneration == null ? 0L : storedAnnotationGeneration;
        return incomingAnnotationGeneration >= stored;
    }

    /**
     * 乱序完成场景：旧任务在新任务之后返回时必须被拒绝。
     */
    public static boolean rejectStaleProjection(Long storedProjectionVersion, long incomingProjectionVersion) {
        return !allowProjectionWrite(storedProjectionVersion, incomingProjectionVersion);
    }
}
