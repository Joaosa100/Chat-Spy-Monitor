package chat;

/*
 * Endereços e nomes compartilhados pelos componentes.
 * Cada valor pode ser trocado na linha de comando com -D<propriedade>=<valor>.
 */
public final class Config {

	private Config() {
	}

	/* Servidor de sockets do chat (Espião) */
	public static final String HOST_ESPIAO = System.getProperty("espiao.host", "localhost");
	public static final int PORTA_CHAT = Integer.getInteger("espiao.porta", 9090);

	/* Respostas do Espião ao pedido de entrada de um usuário */
	public static final String RESPOSTA_OK = "OK";
	public static final String RESPOSTA_ERRO = "ERRO:";

	/* Servidor de nomes do RMI e nome do objeto remoto que publica no MOM */
	public static final String HOST_RMI = System.getProperty("rmi.host", "localhost");
	public static final int PORTA_RMI = Integer.getInteger("rmi.porta", 1099);
	public static final String NOME_RMI = "NotificadorRef";

	/* Broker do MOM e tópico onde ficam as notificações */
	public static final String URL_BROKER = System.getProperty("broker.url", "tcp://localhost:61616");
	public static final String TOPICO_SUSPEITAS = "TOPICO_SUSPEITAS";

	/* Endereço usado no Naming.lookup para encontrar o objeto remoto */
	public static String urlRmi() {
		return "//" + HOST_RMI + ":" + PORTA_RMI + "/" + NOME_RMI;
	}
}
