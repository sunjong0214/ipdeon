package com.ipdeon.member.application;

import java.util.ArrayList;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ipdeon.image.application.ImageOperations;
import com.ipdeon.member.infrastructure.WithdrawalRepository;
import com.ipdeon.sizechart.application.DailyQuota;

@Service
public class MemberWithdrawalService {
    public enum Result { MISSING, CLEANUP_PENDING, COMPLETED }

    private final WithdrawalRepository members;
    private final ImageOperations images;
    private final DailyQuota quota;
    private final TransactionTemplate transaction;

    public MemberWithdrawalService(WithdrawalRepository members, ImageOperations images, DailyQuota quota,
                                   PlatformTransactionManager transactions) {
        this.members = members;
        this.images = images;
        this.quota = quota;
        this.transaction = new TransactionTemplate(transactions);
        this.transaction.setIsolationLevel(TransactionTemplate.ISOLATION_READ_COMMITTED);
    }

    public Result withdraw(long member) {
        var reserved = new ArrayList<String>();
        boolean complete;
        try {
            boolean removed = Boolean.TRUE.equals(transaction.execute(tx -> {
                if (!members.lockMember(member)) return false;
                if (!images.recoverOwner(member)) throw new IllegalStateException("Image recovery pending");
                images.quarantine(member, members.imageKeys(member), reserved);
                members.remove(member);
                return true;
            }));
            if (!removed) return Result.MISSING;
            quota.forget(member);
        } finally {
            // 커밋 여부가 불명확한 경우에도 별도 트랜잭션에서 기록을 다시 읽는다.
            complete = images.finishWithdrawal(reserved);
        }
        return complete ? Result.COMPLETED : Result.CLEANUP_PENDING;
    }
}
