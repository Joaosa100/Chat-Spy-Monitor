package chat;

import java.rmi.Naming;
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

			/*
			 * Colocando no ar o servidor de nomes (o mesmo serviço do rmiregistry)
			 * e associando o nome ao objeto
			 */
			LocateRegistry.createRegistry(Config.PORTA_RMI);
			Naming.rebind("//localhost:" + Config.PORTA_RMI + "/" + Config.NOME_RMI, obj);

			System.out.println("Servidor Registrado como " + Config.NOME_RMI
					+ " na porta " + Config.PORTA_RMI + "!");

			Runtime.getRuntime().addShutdownHook(new Thread(obj::fechar));

		} catch (Exception e) {
			System.out.println("Erro ao registrar o servidor: " + e);
			System.exit(1);
		}
	}
}
