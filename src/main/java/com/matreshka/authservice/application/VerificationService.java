package com.matreshka.authservice.application;

import com.matreshka.authservice.application.model.VerificationType;
import com.matreshka.authservice.application.port.VerificationUseCase;
import com.matreshka.authservice.internal.repo.RedisAuthCacheRepository;
import com.matreshka.authservice.internal.repo.UserRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class VerificationService implements VerificationUseCase {

    private final RedisAuthCacheRepository authCacheRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public boolean verifyCode(String to, String code, VerificationType type){
        log.info("verifyCode called with to={}, code={}, type={}", to, code, type);
        String cacheCode = authCacheRepository.findVerificationCode(to, type);

        if(code == null || !code.equals(cacheCode)){
            return false;
        }

        markVerified(to, type);

        return true;
    }

    private void markVerified(String to, VerificationType type) {
        boolean isEmail = type == VerificationType.EMAIL;

        (isEmail ? userRepository.findByEmail(to) : userRepository.findByPhone(to))
                .ifPresent(user -> {
                    if (isEmail) {
                        user.setEmailVerified(true);
                    } else {
                        user.setPhoneVerified(true);
                    }
                    user.setVerified(user.isEmailVerified() && user.isPhoneVerified());
                    userRepository.save(user);
                });
    }
}
