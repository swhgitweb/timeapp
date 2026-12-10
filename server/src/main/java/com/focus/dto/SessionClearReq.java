package com.focus.dto;

import java.time.LocalDate;

/** 清空专注记录；from / to 都为空时清空全部。 */
public class SessionClearReq {
    private LocalDate from;
    private LocalDate to;

    public LocalDate getFrom() { return from; }
    public void setFrom(LocalDate from) { this.from = from; }
    public LocalDate getTo() { return to; }
    public void setTo(LocalDate to) { this.to = to; }
}