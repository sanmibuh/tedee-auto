package org.sanmibuh.tedee.lock.application;

import org.sanmibuh.ddd.port.Command;

public record UpdateLockCronExpressionCommand(
    int deviceId, String oldCronExpression, String newCronExpression) implements Command {}
