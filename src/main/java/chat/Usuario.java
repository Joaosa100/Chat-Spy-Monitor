package chat;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;

import javax.swing.*;

/*
 * Usuário do chat.
 *
 * Conecta-se por socket ao Espião, que repassa as mensagens para os outros
 * usuários. Uma thread fica lendo o que chega e mostra na tela.
 */
public class Usuario extends JFrame {

	private final JTextField campoNome = new JTextField(15);
	private final JButton botaoEntrar = new JButton("Entrar");
	private final JTextArea chat = new JTextArea(20, 50);
	private final JTextField campoMensagem = new JTextField();
	private final JButton botaoEnviar = new JButton("Enviar");

	private Socket socket;
	private DataInputStream istream;
	private DataOutputStream ostream;

	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> new Usuario().setVisible(true));
	}

	public Usuario() {
		super("Chat - Usuário");
		setDefaultCloseOperation(EXIT_ON_CLOSE);
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				fecharSocket();
			}
		});

		botaoEntrar.addActionListener(e -> entrar());
		campoNome.addActionListener(e -> entrar());

		JPanel topo = new JPanel(new FlowLayout(FlowLayout.LEFT));
		topo.add(new JLabel("Nome:"));
		topo.add(campoNome);
		topo.add(botaoEntrar);
		topo.add(new JLabel("Chat em " + Config.HOST_ESPIAO + ":" + Config.PORTA_CHAT));

		chat.setEditable(false);
		chat.setLineWrap(true);
		chat.setWrapStyleWord(true);
		JScrollPane rolagem = new JScrollPane(chat);
		rolagem.setBorder(BorderFactory.createTitledBorder("Conversa"));

		botaoEnviar.addActionListener(e -> enviar());
		campoMensagem.addActionListener(e -> enviar());

		JPanel rodape = new JPanel(new BorderLayout(6, 6));
		rodape.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		rodape.add(campoMensagem, BorderLayout.CENTER);
		rodape.add(botaoEnviar, BorderLayout.EAST);

		add(topo, BorderLayout.NORTH);
		add(rolagem, BorderLayout.CENTER);
		add(rodape, BorderLayout.SOUTH);

		emConversa(false);
		pack();
		setLocationByPlatform(true);
	}

	/*
	 * Conecta ao Espião e pede para entrar com o nome digitado.
	 * Roda fora da thread da interface para a janela não travar enquanto conecta.
	 */
	private void entrar() {
		String nome = campoNome.getText().strip();
		if (nome.isEmpty()) {
			return;
		}
		campoNome.setEnabled(false);
		botaoEntrar.setEnabled(false);

		new Thread(() -> {
			try {
				Socket novoSocket = new Socket(Config.HOST_ESPIAO, Config.PORTA_CHAT);
				DataOutputStream out = new DataOutputStream(novoSocket.getOutputStream());
				DataInputStream in = new DataInputStream(novoSocket.getInputStream());

				/* A primeira mensagem é o nome; o Espião responde se aceitou */
				out.writeUTF(nome);
				out.flush();
				String resposta = in.readUTF();

				if (!resposta.equals(Config.RESPOSTA_OK)) {
					novoSocket.close();
					recusado(resposta.substring(Config.RESPOSTA_ERRO.length()));
					return;
				}
				socket = novoSocket;
				istream = in;
				ostream = out;
				SwingUtilities.invokeLater(() -> {
					setTitle("Chat - " + nome);
					emConversa(true);
				});
				receber();

			} catch (IOException e) {
				recusado("Não foi possível conectar ao chat em "
						+ Config.HOST_ESPIAO + ":" + Config.PORTA_CHAT + ".");
			}
		}).start();
	}

	/*
	 * Recebe as mensagens repassadas pelo Espião e as mostra na tela,
	 * até a conexão ser encerrada.
	 */
	private void receber() {
		try {
			while (true) {
				String linha = istream.readUTF();
				SwingUtilities.invokeLater(() -> mostrar(linha));
			}
		} catch (IOException e) {
			SwingUtilities.invokeLater(this::desconectado);
		}
	}

	/*
	 * Envia o texto digitado ao Espião. A mensagem volta pelo receptor,
	 * já com horário e nome, junto com as dos outros usuários.
	 */
	private void enviar() {
		String texto = campoMensagem.getText().strip();
		if (texto.isEmpty() || ostream == null) {
			return;
		}
		try {
			ostream.writeUTF(texto);
			ostream.flush();
			campoMensagem.setText("");
		} catch (IOException e) {
			fecharSocket();
		}
		campoMensagem.requestFocusInWindow();
	}

	private void mostrar(String linha) {
		chat.append(linha + "\n");
		chat.setCaretPosition(chat.getDocument().getLength());
	}

	private void recusado(String motivo) {
		SwingUtilities.invokeLater(() -> {
			emConversa(false);
			JOptionPane.showMessageDialog(this, motivo, "Entrar no chat", JOptionPane.WARNING_MESSAGE);
		});
	}

	private void desconectado() {
		mostrar("*** Conexão com o chat encerrada ***");
		setTitle("Chat - Usuário");
		ostream = null;
		emConversa(false);
	}

	/* Habilita o campo de nome ou o de mensagens, conforme o usuário esteja ou não no chat */
	private void emConversa(boolean conectado) {
		campoNome.setEnabled(!conectado);
		botaoEntrar.setEnabled(!conectado);
		campoMensagem.setEnabled(conectado);
		botaoEnviar.setEnabled(conectado);
		(conectado ? campoMensagem : campoNome).requestFocusInWindow();
	}

	private void fecharSocket() {
		try {
			if (socket != null) {
				socket.close();
			}
		} catch (IOException e) {
			// já estava fechado
		}
	}
}
