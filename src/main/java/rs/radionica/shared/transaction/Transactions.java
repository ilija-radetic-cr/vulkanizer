package rs.radionica.shared.transaction;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.function.Function;
import org.jdbi.v3.core.Handle;
import org.jdbi.v3.core.Jdbi;

/** Owns Jdbi handles for the duration of a business operation. */
public final class Transactions {
    private static final class TransactionState {
        private final Handle handle;
        private boolean rollbackOnly;

        private TransactionState(Handle handle) {
            this.handle = handle;
        }
    }

    private final Jdbi jdbi;
    private final ThreadLocal<TransactionState> current = new ThreadLocal<>();

    public Transactions(Jdbi jdbi) {
        this.jdbi = jdbi;
    }

    public <T> T withHandle(Function<Handle, T> work) {
        TransactionState state = current.get();
        return state == null ? jdbi.withHandle(work::apply) : work.apply(state.handle);
    }

    public <T> T inTransaction(JdbiTransaction options, Function<Handle, T> work) {
        TransactionState state = current.get();
        if (state != null) {
            try {
                return work.apply(state.handle);
            } catch (RuntimeException | Error error) {
                state.rollbackOnly = true;
                throw error;
            }
        }
        try {
            return jdbi.withHandle(handle -> {
                Connection connection = handle.getConnection();
                boolean previousReadOnly = connection.isReadOnly();
                int previousIsolation = connection.getTransactionIsolation();
                try {
                    if (options.readOnly()) connection.setReadOnly(true);
                    if (options.repeatableRead()) connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
                    TransactionState active = new TransactionState(handle);
                    current.set(active);
                    return handle.inTransaction(ignored -> {
                        T result = work.apply(handle);
                        if (active.rollbackOnly) throw new IllegalStateException("Transaction was marked for rollback");
                        return result;
                    });
                } finally {
                    current.remove();
                    if (connection.getTransactionIsolation() != previousIsolation)
                        connection.setTransactionIsolation(previousIsolation);
                    if (connection.isReadOnly() != previousReadOnly) connection.setReadOnly(previousReadOnly);
                }
            });
        } catch (SQLException error) {
            throw new IllegalStateException("Could not configure the database transaction", error);
        }
    }

    public <T> T repository(Class<T> type) {
        T onDemand = jdbi.onDemand(type);
        Object proxy = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (ignored, method, args) -> {
            TransactionState state = current.get();
            T target = state == null ? onDemand : state.handle.attach(type);
            try {
                return method.invoke(target, args);
            } catch (InvocationTargetException error) {
                throw error.getCause();
            }
        });
        return type.cast(proxy);
    }
}
