package com.wxl.backend.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("sys_role")
public class SysRole {

    /** 雪花算法生成，非数据库自增 */
    @TableId(value = "role_id", type = IdType.ASSIGN_ID)
    private Long roleId;

    private String roleName;

    /** 角色标识，Sa-Token 校验用，如 admin */
    private String roleKey;

    /** 显示顺序 */
    private Integer sort;

    /** 1-正常 2-禁用 */
    private Integer status;

    private String remark;

    @TableLogic
    private Integer isDeleted;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
