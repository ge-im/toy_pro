package com.example.demo.like.domain.repository;

import java.util.Map;

import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.stereotype.Repository;

import com.example.demo.infra.redis.executor.ReactiveStringRedisExecutor;
import com.example.demo.like.domain.model.LikeHistory;

import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

@RequiredArgsConstructor
@Repository
public class LikeHistoryRetryRedisRepository {

	private final ReactiveStringRedisExecutor redisExecutor;
	private static final String STREAM_HISTORY_RETRY_KEY = "like:history:retry";
	
	public Mono<RecordId> addHistoryRetry(LikeHistory history) {
		Map<String, String> value = Map.of(
					"eventID", history.getEventId()
					, "targetType", history.getTargetType()
					, "targetSn", String.valueOf(history.getTargetSn())
					, "userSn", String.valueOf(history.getUserSn())
					, "actionType", history.getActionType()
					, "eventDt", history.getEventDt().toString()
				);
		
		return redisExecutor.xadd(STREAM_HISTORY_RETRY_KEY, value);
	}
	
}
