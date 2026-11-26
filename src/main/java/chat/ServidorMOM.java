package chat;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.DeliveryMode;
import javax.jms.JMSException;
import javax.jms.MapMessage;
import javax.jms.MessageProducer;
import javax.jms.Session;
import javax.jms.Topic;

import org.apache.activemq.ActiveMQConnectionFactory;

/*
 * Objeto remoto que implementa a interface NotificadorItf.
 * Cada notificação recebida por RMI é publicada no tópico do MOM.
 */
public class ServidorMOM extends UnicastRemoteObject implements NotificadorItf {

	private Connection connection;
	private Session session;
	private MessageProducer publisher;

	public ServidorMOM() throws RemoteException, JMSException {
		super();
		conectar();
		System.out.println("Servidor criado! Publicando no tópico " + Config.TOPICO_SUSPEITAS
				+ " do broker " + Config.URL_BROKER);
	}

	private void conectar() throws JMSException {

		/*
		 * Estabelecendo conexão com o Servidor JMS
		 */
		ConnectionFactory connectionFactory = new ActiveMQConnectionFactory(Config.URL_BROKER);
		connection = connectionFactory.createConnection();
		connection.start();

		/*
		 * Criando Session
		 */
		session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);

		/*
		 * Criando Topic
		 */
		Topic topico = session.createTopic(Config.TOPICO_SUSPEITAS);

		/*
		 * Criando Publisher. As notificações são persistentes: o broker as
		 * guarda até o Mediador recebê-las, mesmo que ele esteja fechado.
		 */
		publisher = session.createProducer(topico);
		publisher.setDeliveryMode(DeliveryMode.PERSISTENT);
	}

	/*
	 * Método invocado remotamente pelo Espião.
	 * É synchronized porque o RMI atende cada chamada em uma thread e a
	 * Session JMS não pode ser usada por duas threads ao mesmo tempo.
	 */
	@Override
	public synchronized void notificar(Notificacao notificacao) throws RemoteException {
		System.out.println("Recebido: " + notificacao.usuario() + ": " + notificacao.mensagem());
		try {
			publicar(notificacao);
		} catch (JMSException primeiraFalha) {

			/* A conexão com o broker pode ter caído: reconecta e tenta mais uma vez */
			try {
				fechar();
				conectar();
				publicar(notificacao);
			} catch (JMSException e) {
				System.out.println("Broker indisponível: " + e.getMessage());
				throw new RemoteException("Broker indisponível em " + Config.URL_BROKER, e);
			}
		}
		System.out.println("Publicado no tópico " + Config.TOPICO_SUSPEITAS);
	}

	private void publicar(Notificacao notificacao) throws JMSException {

		/*
		 * Criando a mensagem com um campo para cada informação da notificação
		 */
		MapMessage message = session.createMapMessage();
		message.setString("horario", notificacao.horario());
		message.setString("usuario", notificacao.usuario());
		message.setString("mensagem", notificacao.mensagem());
		message.setString("palavras", String.join(", ", notificacao.palavras()));

		/*
		 * Publicando a mensagem no tópico
		 */
		publisher.send(message);
	}

	public synchronized void fechar() {
		try {
			if (connection != null) {
				connection.close();
			}
		} catch (JMSException e) {
			// a conexão já estava fechada
		}
	}
}
