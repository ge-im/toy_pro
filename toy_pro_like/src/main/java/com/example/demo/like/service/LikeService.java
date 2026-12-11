package com.example.demo.like.service;

import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import com.example.demo.common.error.code.BusinessErrorCode;
import com.example.demo.common.error.exception.BusinessException;
import com.example.demo.like.domain.model.LikeHistory;
import com.example.demo.like.domain.repository.LikeHistoryRepository;
import com.example.demo.like.domain.repository.LikeHistoryRetryRedisRepository;
import com.example.demo.like.domain.repository.LikeRedisRepository;
import com.example.demo.like.enums.LikeActionType;
import com.example.demo.like.enums.TargetType;
import com.example.demo.like.infra.redis.LikeRedisKeyGenerator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@RequiredArgsConstructor
@Slf4j
public class LikeService {
	
	private final LikeRedisRepository redisRepository;
	private final LikeHistoryRepository historyRepository;
	private final LikeHistoryRetryRedisRepository retryRepository;
	private final LikeRedisKeyGenerator keyGenerator;

	public Mono<Boolean> isLiked(TargetType targetType, long targetSn, long userSn) {
		return redisRepository.isLiked(keyGenerator.generate(targetType, targetSn), userSn);
	}
	
	public Mono<Long> countLikes(TargetType targetType, long targetSn) {
		return redisRepository.countLikes(keyGenerator.generate(targetType, targetSn));
	}
	
	public Flux<Long> findIsLikedUsers(TargetType targetType, long targetSn) {
		return redisRepository.findIsLikedUsers(keyGenerator.generate(targetType, targetSn));
	}
	
	public Mono<Void> like(TargetType targetType, long targetSn, long userSn) {
		String key = keyGenerator.generate(targetType, targetSn);
		
		return redisRepository
				.isLiked(key, userSn)
				.flatMap(isLiked -> {
					if(isLiked)
						return Mono.error(new BusinessException(BusinessErrorCode.LIKE_ALREADY_EXISTS));
					else
						return redisRepository.addLike(key, userSn);
				})
				.flatMap(isAdded -> {
					if(!isAdded) 
						return Mono.error(new BusinessException(BusinessErrorCode.LIKE_ALREADY_EXISTS));
					
					return saveLikeHistoryRetry(getHistory(targetType, targetSn, userSn, LikeActionType.ADD));
				});
	}
	
	public Mono<Void> unLike(TargetType targetType, long targetSn, long userSn) {
		String key = keyGenerator.generate(targetType, targetSn);
		
		return redisRepository
					.isLiked(key, userSn)
					.flatMap(isLiked -> {
						if(isLiked)
							return redisRepository.removeLike(key, userSn);
						else
							return Mono.error(new BusinessException(BusinessErrorCode.OBJECT_NOT_FOUND));
					})
					.flatMap(isRemoved -> {
						if(!isRemoved)
							return Mono.error(new BusinessException(BusinessErrorCode.OBJECT_NOT_FOUND));
						
						return saveLikeHistoryRetry(getHistory(targetType, targetSn, userSn, LikeActionType.REMOVE));
					});
	}
	
	private Mono<Void> saveLikeHistoryRetry(LikeHistory history){
		return historyRepository
				.save(history)
				.then()
				.onErrorResume(DataAccessException.class, dataError -> 
					retryRepository.addHistoryRetry(history)
							.doOnError(retryError -> 
								log.error("[RETRY_REDIS_ADD_ERROR] Failed to register like history retry event. eventId={}"
										, history.getEventId()
										, retryError)
							)
							.then()
				);
	}
	
	private LikeHistory getHistory(TargetType targetType, long targetSn, long userSn, LikeActionType actionType) {
		LikeHistory result = new LikeHistory();
		
		result.setTargetType(targetType.getValue());
		result.setTargetSn(targetSn);
		result.setUserSn(userSn);
		result.setActionType(actionType.getValue());
		result.setRedDt(LocalDateTime.now());
		result.setEventId(UUID.randomUUID().toString());
		result.setEventDt(LocalDateTime.now());
		
		
		return result;
	}
	
}
