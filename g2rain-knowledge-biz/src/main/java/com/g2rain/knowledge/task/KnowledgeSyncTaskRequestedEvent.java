package com.g2rain.knowledge.task;

/** Fired after a SYNC task has already been claimed with fencing. */
public record KnowledgeSyncTaskRequestedEvent(TaskLease lease) {
}
