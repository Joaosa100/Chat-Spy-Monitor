package chat;

import java.rmi.Naming;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;

/*
 * Processo que roda na máquina do MOM.
 * Cria o objeto remoto ServidorMOM e o registra no servidor de nomes do RMI,
 * para que o Espião o encontre pelo nome e invoque o método notificar.
 */
public class Registrador {

	public static void main(String[] args) {
		try {

			/*
			 * Instanciando o objeto remoto (já conectado ao broker)
			 */
			ServidorMOM obj = new ServidorMOM();

			prepararServidorDeNomes();

			/*
			 * Associando o nome ao objeto no servidor de nomes
			 */
			Naming.rebind("//localhost:" + Config.PORTA_RMI + "/" + Config.NOME_RMI, obj);

			System.out.println("Servidor Registrado como " + Config.NOME_RMI
					+ " na porta " + Config.PORTA_RMI + "!");

			Runtime.getRuntime().addShutdownHook(new Thread(obj::fechar));

		} catch (Exception e) {
			System.out.println("Erro ao registrar o servidor: " + e);

			/* O rmiregistry precisa conhecer a interface remota para guardar a referência */
			if (String.valueOf(e.getMessage()).contains("ClassNotFoundException")) {
				System.out.println("Inicie o rmiregistry com o jar do projeto no classpath:");
				System.out.println("  rmiregistry -J-cp -Jtarget\\chat-spy-monitor.jar");
			}
			System.exit(1);
		}
	}

	/*
	 * Usa o rmiregistry que já estiver no ar nesta porta.
	 * Se não houver nenhum, coloca o servidor de nomes no ar dentro deste processo.
	 */
	private static void prepararServidorDeNomes() throws RemoteException {
		try {
			LocateRegistry.getRegistry(Config.PORTA_RMI).list();
			System.out.println("Usando o rmiregistry em execução na porta " + Config.PORTA_RMI);
		} catch (RemoteException e) {
			LocateRegistry.createRegistry(Config.PORTA_RMI);
			System.out.println("Servidor de nomes criado na porta " + Config.PORTA_RMI);
		}
	}
}
