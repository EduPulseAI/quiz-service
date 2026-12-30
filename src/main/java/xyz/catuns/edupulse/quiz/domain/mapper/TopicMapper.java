package xyz.catuns.edupulse.quiz.domain.mapper;

import org.mapstruct.Mapper;
import xyz.catuns.edupulse.quiz.domain.dto.topic.CreateTopicRequest;
import xyz.catuns.edupulse.quiz.domain.dto.topic.TopicResponse;
import xyz.catuns.edupulse.quiz.domain.entity.Topic;

import static org.mapstruct.InjectionStrategy.CONSTRUCTOR;
import static org.mapstruct.MappingConstants.ComponentModel.SPRING;
import static org.mapstruct.ReportingPolicy.IGNORE;

@Mapper(
    componentModel = SPRING,
    injectionStrategy = CONSTRUCTOR,
    unmappedTargetPolicy = IGNORE)
public interface TopicMapper {

    Topic toEntity(CreateTopicRequest request);

    TopicResponse toResponse(Topic topic);
}
