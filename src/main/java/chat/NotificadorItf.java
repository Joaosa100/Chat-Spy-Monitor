package chat;

import java.rmi.Remote;
import java.rmi.RemoteException;

/*
 * Interface remota: o único método que o Espião pode invocar no lado do MOM.
 */
public interface NotificadorItf extends Remote {

	void notificar(Notificacao notificacao) throws RemoteException;

}
