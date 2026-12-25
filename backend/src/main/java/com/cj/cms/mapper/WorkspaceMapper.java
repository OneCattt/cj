package com.cj.cms.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cj.cms.entity.Workspace;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 外贸企业工作空间表 Mapper。
 */
public interface WorkspaceMapper extends BaseMapper<Workspace> {

    /**
     * 按工作空间 ID 加悲观行锁查询，用于并发建站等额度校验串行化（Q25、Q53）。
     *
     * @param id 工作空间主键 ID
     * @return 未删除的工作空间记录，不存在时返回 null
     */
    @Select("SELECT * FROM workspace WHERE id = #{id} AND is_deleted = 0 FOR UPDATE")
    Workspace selectByIdForUpdate(@Param("id") Long id);
}
