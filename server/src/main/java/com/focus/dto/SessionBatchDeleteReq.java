package com.focus.dto;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.List;

/** 批量删除专注记录，最多一次 500 条。 */
public class SessionBatchDeleteReq {
    @NotEmpty
    @Size(max = 500)
    private List<@NotNull Long> ids;

    public List<Long> getIds() { return ids; }
    public void setIds(List<Long> ids) { this.ids = ids; }
}