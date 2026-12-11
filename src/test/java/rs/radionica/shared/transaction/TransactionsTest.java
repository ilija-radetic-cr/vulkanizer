package rs.radionica.shared.transaction;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.sql.Connection;
import org.jdbi.v3.core.Handle;
import org.jdbi.v3.core.HandleCallback;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import rs.radionica.config.JdbiTransactionConfig;

class TransactionsTest {
    public interface Repository {
        void save();
    }

    public static class Operation {
        private final Repository repository;
        public Operation(Repository repository) { this.repository = repository; }
        @JdbiTransaction
        public void execute() { repository.save(); }
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void springProxyStartsJdbiTransactionAndAttachesRepositoryToItsHandle() throws Exception {
        Jdbi jdbi = mock(Jdbi.class);
        Handle handle = mock(Handle.class);
        Connection connection = mock(Connection.class);
        Repository onDemand = mock(Repository.class);
        Repository attached = mock(Repository.class);
        when(jdbi.onDemand(Repository.class)).thenReturn(onDemand);
        when(handle.attach(Repository.class)).thenReturn(attached);
        when(handle.getConnection()).thenReturn(connection);
        when(jdbi.withHandle(any())).thenAnswer(call -> ((HandleCallback) call.getArgument(0)).withHandle(handle));
        when(handle.inTransaction(any())).thenAnswer(call -> ((HandleCallback) call.getArgument(0)).withHandle(handle));

        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(Jdbi.class, () -> jdbi);
            context.register(JdbiTransactionConfig.class);
            context.registerBean(Repository.class, () -> context.getBean(Transactions.class).repository(Repository.class));
            context.registerBean(Operation.class, () -> new Operation(context.getBean(Repository.class)));
            context.refresh();
            var operation = context.getBean(Operation.class);
            assertTrue(AopUtils.isAopProxy(operation));
            operation.execute();
            verify(handle).inTransaction(any());
            verify(attached).save();
            verifyNoInteractions(onDemand);

            doThrow(new IllegalStateException("failed")).when(attached).save();
            assertThrows(IllegalStateException.class, operation::execute);
            verify(handle, times(2)).inTransaction(any());
            context.getBean(Repository.class).save();
            verify(onDemand).save();
        }
    }
}
