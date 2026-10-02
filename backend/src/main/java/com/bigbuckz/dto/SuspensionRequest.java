package com.bigbuckz.dto;

import java.time.OffsetDateTime;

public class SuspensionRequest {

    private OffsetDateTime suspensionStart;
    private OffsetDateTime suspensionEnd;

    public SuspensionRequest() {
    }

    public OffsetDateTime getSuspensionStart() {
        return suspensionStart;
    }

    public void setSuspensionStart(OffsetDateTime suspensionStart) {
        this.suspensionStart = suspensionStart;
    }

    public OffsetDateTime getSuspensionEnd() {
        return suspensionEnd;
    }

    public void setSuspensionEnd(OffsetDateTime suspensionEnd) {
        this.suspensionEnd = suspensionEnd;
    }
}
