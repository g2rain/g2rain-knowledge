package com.g2rain.knowledge.task;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 统一任务领取额度：PROJECTION 高、PROCESS 普通、ANNOTATION 低，防止补标饿死可见性同步。
 */
@ConfigurationProperties(prefix = "g2rain.knowledge.tasks.claim-quotas")
public class TaskClaimQuotas {

    private int projection = 8;
    private int process = 4;
    private int annotation = 2;

    public int getProjection() {
        return projection;
    }

    public void setProjection(int projection) {
        this.projection = projection;
    }

    public int getProcess() {
        return process;
    }

    public void setProcess(int process) {
        this.process = process;
    }

    public int getAnnotation() {
        return annotation;
    }

    public void setAnnotation(int annotation) {
        this.annotation = annotation;
    }
}
