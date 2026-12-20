package com.g2rain.knowledge.dao;

import com.g2rain.knowledge.dao.po.KnowledgeTaskPo;
import com.g2rain.knowledge.dto.KnowledgeTaskSelectDto;
import com.g2rain.data.isolation.annotations.DataIsolation;
import com.g2rain.data.isolation.annotations.IgnoreIsolation;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Param;

/**
 * 知识解析与索引处理任务表数据访问接口
 * 表名: knowledge_task
 *
 * @author G2rain Generator
 */
@Mapper
@DataIsolation(organIdPropertyName = "organId", organIdColumnName = "organ_id")
public interface KnowledgeTaskDao {

    /**
     * 插入单条记录
     *
     * @param entity 实体对象
     * @return 影响行数
     */
    int insert(KnowledgeTaskPo entity);

    /**
     * 批量插入记录
     *
     * @param list 实体对象列表
     * @return 影响行数
     */
    int insertMultiple(List<KnowledgeTaskPo> list);

    /**
     * 根据 ID 更新记录
     *
     * @param entity 实体对象
     * @return 影响行数
     */
    int update(KnowledgeTaskPo entity);

    /**
     * 根据 ID 删除记录
     *
     * @param id 主键 ID
     * @return 影响行数
     */
    int delete(Long id);

    /**
     * 根据ID和Version更新记录（乐观锁更新）
     *
     * @param entity 实体对象（必须包含version字段）
     * @return 影响行数
     */
    int updateByVersion(KnowledgeTaskPo entity);

    /**
     * 根据 ID 查询记录
     *
     * @param id 主键 ID
     * @return 实体对象
     */
    KnowledgeTaskPo selectById(Long id);

    /**
     * 根据查询入参 DTO 筛选列表
     *
     * @param selectDto 查询条件 DTO
     * @return 实体对象列表
     */
    List<KnowledgeTaskPo> selectList(KnowledgeTaskSelectDto selectDto);

    /**
     * 插入单条记录（忽略数据隔离）
     *
     * @param entity 实体对象
     * @return 影响行数
     */
    @IgnoreIsolation
    int insertWithoutIsolation(KnowledgeTaskPo entity);

    /**
     * 根据ID更新记录（忽略数据隔离）
     *
     * @param entity 实体对象
     * @return 影响行数
     */
    @IgnoreIsolation
    int updateWithoutIsolation(KnowledgeTaskPo entity);

    /**
     * 根据ID查询记录（忽略数据隔离）
     *
     * @param id 主键 ID
     * @return 实体对象
     */
    @IgnoreIsolation
    KnowledgeTaskPo selectByIdWithoutIsolation(Long id);

    /**
     * 根据查询入参DTO筛选列表（忽略数据隔离）
     *
     * @param selectDto 查询条件 DTO
     * @return 实体对象列表
     */
    @IgnoreIsolation
    List<KnowledgeTaskPo> selectListWithoutIsolation(KnowledgeTaskSelectDto selectDto);

    /**
     * 原子领取：PENDING 到期或 RUNNING 租约过期均可；成功后 lease_generation 自增。
     */
    int claim(@Param("organId") Long organId, @Param("taskId") Long taskId, @Param("expectedVersion") Integer expectedVersion,
              @Param("workerId") String workerId, @Param("leaseExpireTime") LocalDateTime leaseExpireTime,
              @Param("now") LocalDateTime now);

    @org.apache.ibatis.annotations.Update("""
        UPDATE knowledge_task SET task_status='PENDING', available_time=DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 5 MINUTE),
        lease_owner=NULL, lease_expire_time=NULL, version=version+1
        WHERE organ_id=#{organId} AND id=#{taskId} AND task_status='RUNNING'
        AND lease_owner=#{workerId} AND lease_generation=#{generation} AND delete_flag=0
        """)
    int deferAnnotation(@Param("organId") Long organId, @Param("taskId") Long taskId,
                        @Param("workerId") String workerId, @Param("generation") long generation);

    int complete(@Param("organId") Long organId, @Param("taskId") Long taskId, @Param("workerId") String workerId,
                 @Param("leaseGeneration") long leaseGeneration,
                 @Param("expectedVersion") Integer expectedVersion, @Param("now") LocalDateTime now);

    int fail(@Param("organId") Long organId, @Param("taskId") Long taskId, @Param("workerId") String workerId,
             @Param("leaseGeneration") long leaseGeneration,
             @Param("expectedVersion") Integer expectedVersion, @Param("errorCode") String errorCode,
             @Param("errorSummary") String errorSummary, @Param("now") LocalDateTime now);

    /**
     * 按任务家族选取可领取候选（不含数据隔离时由调用方保证 organ 范围或使用 WithoutIsolation）。
     */
    List<KnowledgeTaskPo> selectClaimCandidates(@Param("organId") Long organId,
                                                @Param("taskType") String taskType,
                                                @Param("syncType") String syncType,
                                                @Param("now") LocalDateTime now,
                                                @Param("limit") int limit);

    @IgnoreIsolation
    List<KnowledgeTaskPo> selectClaimCandidatesWithoutIsolation(@Param("organId") Long organId,
                                                                @Param("taskType") String taskType,
                                                                @Param("syncType") String syncType,
                                                                @Param("now") LocalDateTime now,
                                                                @Param("limit") int limit);

    int retryFailed(@Param("organId") Long organId, @Param("taskId") Long taskId,
                    @Param("expectedVersion") Integer expectedVersion, @Param("availableTime") LocalDateTime availableTime,
                    @Param("updateTime") LocalDateTime updateTime);

    int cancelPending(@Param("organId") Long organId, @Param("taskId") Long taskId,
                      @Param("expectedVersion") Integer expectedVersion, @Param("finishedTime") LocalDateTime finishedTime,
                      @Param("updateTime") LocalDateTime updateTime);

    int armPending(@Param("organId") Long organId, @Param("taskId") Long taskId,
                   @Param("expectedVersion") Integer expectedVersion, @Param("availableTime") LocalDateTime availableTime,
                   @Param("updateTime") LocalDateTime updateTime);
}
