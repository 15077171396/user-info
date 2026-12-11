package com.wxl.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "角色列表查询条件")
public class RolePageQuery {

    @Schema(description = "页码，从 1 开始", example = "1")
    private long pageNum = 1;

    @Schema(description = "每页条数，最大 100", example = "10")
    private long pageSize = 10;

    @Schema(description = "角色名称，模糊匹配")
    private String roleName;

    @Schema(description = "角色标识，模糊匹配")
    private String roleKey;

    @Schema(description = "状态：1-正常 2-禁用")
    private Integer status;
}
