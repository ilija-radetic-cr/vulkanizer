package rs.radionica.config;

import org.aopalliance.intercept.MethodInterceptor;
import org.jdbi.v3.core.Jdbi;
import org.springframework.aop.support.AopUtils;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import rs.radionica.shared.transaction.JdbiTransaction;
import rs.radionica.shared.transaction.Transactions;

@Configuration
@EnableTransactionManagement
public class JdbiTransactionConfig {
    @Bean
    Transactions transactions(Jdbi jdbi) {
        return new Transactions(jdbi);
    }

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    DefaultPointcutAdvisor jdbiTransactionAdvisor(Transactions transactions) {
        MethodInterceptor interceptor = invocation -> {
            var method = AopUtils.getMostSpecificMethod(invocation.getMethod(), invocation.getThis().getClass());
            var options = method.getAnnotation(JdbiTransaction.class);
            return transactions.inTransaction(options, handle -> {
                try {
                    return invocation.proceed();
                } catch (Throwable error) {
                    return sneakyThrow(error);
                }
            });
        };
        return new DefaultPointcutAdvisor(new AnnotationMatchingPointcut(null, JdbiTransaction.class, true), interceptor);
    }

    @SuppressWarnings("unchecked")
    private static <T, E extends Throwable> T sneakyThrow(Throwable error) throws E {
        throw (E) error;
    }
}
