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
@TableName("sys_permission")
public class SysPermission {

    /** 雪花算法生成，非数据库自增 */
    @TableId(value = "permission_id", type = IdType.ASSIGN_ID)
    private Long permissionId;

    /** 父权限ID，0 表示根节点 */
    private Long parentId;

    private String permissionName;

    /** 类型：1-目录 2-菜单 3-按钮 */
    private Integer type;

    /** 权限标识，如 system:user:list */
    private String perms;

    /** 路由地址 */
    private String path;

    /** 前端组件路径 */
    private String component;

    private String icon;

    private Integer sort;

    /** 是否显示：0-隐藏 1-显示 */
    private Integer visible;

    /** 1-正常 2-禁用 */
    private Integer status;

    @TableLogic
    private Integer isDeleted;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
