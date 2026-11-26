package chat;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.InvalidClientIDException;
import javax.jms.JMSException;
import javax.jms.MapMessage;
import javax.jms.Message;
import javax.jms.MessageConsumer;
import javax.jms.MessageListener;
import javax.jms.Session;
import javax.jms.Topic;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

import org.apache.activemq.ActiveMQConnectionFactory;

/*
 * Mediador - assinante do tópico de notificações no MOM.
 *
 * A assinatura é durável: enquanto o Mediador está fechado, o broker guarda as
 * notificações e as entrega assim que ele abrir de novo.
 */
public class Mediador extends JFrame implements MessageListener {

	private static final String CLIENT_ID = "mediador";
	private static final String ASSINATURA = "mediador-suspeitas";

	private final DefaultTableModel tabela = new DefaultTableModel(
			new String[] { "Horário", "Usuário", "Mensagem", "Palavras suspeitas" }, 0) {
		@Override
		public boolean isCellEditable(int linha, int coluna) {
			return false;
		}
	};
	private final JLabel rotuloTotal = new JLabel("Notificações recebidas: 0");
	private final JLabel rotuloStatus = new JLabel("Conectando ao broker...");
	private int recebidas;

	private Connection connection;

	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			Mediador mediador = new Mediador();
			mediador.setVisible(true);
			mediador.conectar();
		});
	}

	public Mediador() {
		super("Mediador - Notificações Suspeitas");
		setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				fecharConexao();
				System.exit(0);
			}
		});

		rotuloTotal.setFont(rotuloTotal.getFont().deriveFont(Font.BOLD, 14f));
		JPanel topo = new JPanel(new FlowLayout(FlowLayout.LEFT));
		topo.add(rotuloTotal);

		JTable notificacoes = new JTable(tabela);
		notificacoes.setRowHeight(22);
		notificacoes.getColumnModel().getColumn(0).setPreferredWidth(140);
		notificacoes.getColumnModel().getColumn(1).setPreferredWidth(90);
		notificacoes.getColumnModel().getColumn(2).setPreferredWidth(360);
		notificacoes.getColumnModel().getColumn(3).setPreferredWidth(160);
		JScrollPane rolagem = new JScrollPane(notificacoes);
		rolagem.setBorder(BorderFactory.createTitledBorder("Mais recentes primeiro"));

		JPanel rodape = new JPanel(new FlowLayout(FlowLayout.LEFT));
		rodape.add(rotuloStatus);

		add(topo, BorderLayout.NORTH);
		add(rolagem, BorderLayout.CENTER);
		add(rodape, BorderLayout.SOUTH);
		setSize(780, 420);
		setLocationRelativeTo(null);
	}

	private void conectar() {
		try {

			/*
			 * Estabelecendo conexão com o Servidor JMS.
			 * O clientID identifica este assinante para a assinatura durável.
			 */
			ConnectionFactory connectionFactory = new ActiveMQConnectionFactory(Config.URL_BROKER);
			connection = connectionFactory.createConnection();
			connection.setClientID(CLIENT_ID);

			/*
			 * Criando Session
			 */
			Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);

			/*
			 * Criando Topic
			 */
			Topic topico = session.createTopic(Config.TOPICO_SUSPEITAS);

			/*
			 * Criando Subscriber durável e setando Listener
			 */
			MessageConsumer subscriber = session.createDurableSubscriber(topico, ASSINATURA);
			subscriber.setMessageListener(this);

			connection.start();
			rotuloStatus.setText("Inscrito no tópico " + Config.TOPICO_SUSPEITAS + " em " + Config.URL_BROKER);

		} catch (InvalidClientIDException e) {

			/* O broker recusa um segundo assinante com o mesmo clientID */
			fecharConexao();
			JOptionPane.showMessageDialog(this, "Já existe um Mediador aberto.",
					"Mediador", JOptionPane.WARNING_MESSAGE);
			System.exit(0);

		} catch (JMSException e) {
			fecharConexao();
			JOptionPane.showMessageDialog(this,
					"Não foi possível conectar ao broker em " + Config.URL_BROKER + "\n" + e.getMessage(),
					"Erro de conexão", JOptionPane.ERROR_MESSAGE);
			System.exit(1);
		}
	}

	/*
	 * Chamado pelo broker sempre que uma nova notificação chega ao tópico.
	 */
	@Override
	public void onMessage(Message message) {
		try {
			if (!(message instanceof MapMessage mensagem)) {
				return;
			}
			Object[] linha = {
					mensagem.getString("horario"),
					mensagem.getString("usuario"),
					mensagem.getString("mensagem"),
					mensagem.getString("palavras")
			};

			SwingUtilities.invokeLater(() -> {
				tabela.insertRow(0, linha);
				recebidas++;
				rotuloTotal.setText("Notificações recebidas: " + recebidas);
				rotuloStatus.setText("Nova notificação: " + linha[1] + " às " + linha[0]);
				Toolkit.getDefaultToolkit().beep();
			});
		} catch (JMSException e) {
			e.printStackTrace();
		}
	}

	private void fecharConexao() {
		try {
			if (connection != null) {
				connection.close();
			}
		} catch (JMSException e) {
			// a conexão já estava fechada
		}
	}
}
