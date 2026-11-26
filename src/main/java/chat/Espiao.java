package chat;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.rmi.Naming;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.swing.*;
import javax.swing.text.BadLocationException;
import javax.swing.text.Style;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

/*
 * Espião - servidor de sockets do chat.
 *
 * Todos os usuários se conectam a ele, então toda mensagem passa por aqui antes
 * de ser repassada aos outros. Quando uma mensagem contém palavras suspeitas,
 * o Espião invoca por RMI o método notificar do objeto remoto que publica no MOM.
 */
public class Espiao extends JFrame {

	private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
	private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

	private final JTextField campoPalavras = new JTextField(30);
	private final JLabel rotuloPalavras = new JLabel();
	private final JTextPane log = new JTextPane();
	private final DefaultListModel<String> usuariosOnline = new DefaultListModel<>();
	private final JLabel rotuloStatus = new JLabel(" ");
	private final Style estiloNormal;
	private final Style estiloSuspeita;
	private final Style estiloSistema;
	private final Style estiloErro;

	/* Conexões dos usuários que estão no chat */
	private final List<Conexao> conexoes = new CopyOnWriteArrayList<>();

	/* Palavras suspeitas já normalizadas (minúsculas e sem acento) */
	private volatile Set<String> palavrasSuspeitas = Set.of();

	/*
	 * As chamadas RMI rodam em uma thread própria, em ordem, para o chat não
	 * ficar esperando a resposta do servidor do MOM.
	 */
	private final ExecutorService envios = Executors.newSingleThreadExecutor();
	private NotificadorItf notificador;
	private int enviadas;
	private int naoEntregues;

	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			Espiao espiao = new Espiao();
			espiao.setVisible(true);
			espiao.iniciarServidor();
		});
	}

	public Espiao() {
		super("Espião - Monitor do Chat");
		setDefaultCloseOperation(EXIT_ON_CLOSE);

		JButton botaoAplicar = new JButton("Aplicar");
		botaoAplicar.addActionListener(e -> aplicarPalavras());
		campoPalavras.addActionListener(e -> aplicarPalavras());

		JPanel linhaCampo = new JPanel(new FlowLayout(FlowLayout.LEFT));
		linhaCampo.add(new JLabel("Palavras suspeitas:"));
		linhaCampo.add(campoPalavras);
		linhaCampo.add(botaoAplicar);

		JPanel linhaRotulo = new JPanel(new FlowLayout(FlowLayout.LEFT));
		linhaRotulo.add(rotuloPalavras);

		JPanel topo = new JPanel(new BorderLayout());
		topo.setBorder(BorderFactory.createTitledBorder("Separe as palavras por vírgula. Ex.: bomba, ataque, senha"));
		topo.add(linhaCampo, BorderLayout.NORTH);
		topo.add(linhaRotulo, BorderLayout.SOUTH);

		log.setEditable(false);
		JScrollPane rolagemLog = new JScrollPane(log);
		rolagemLog.setBorder(BorderFactory.createTitledBorder("Mensagens do chat"));
		rolagemLog.setPreferredSize(new Dimension(560, 380));

		JList<String> lista = new JList<>(usuariosOnline);
		JScrollPane rolagemLista = new JScrollPane(lista);
		rolagemLista.setBorder(BorderFactory.createTitledBorder("Usuários online"));
		rolagemLista.setPreferredSize(new Dimension(160, 380));

		JPanel rodape = new JPanel(new FlowLayout(FlowLayout.LEFT));
		rodape.add(rotuloStatus);

		add(topo, BorderLayout.NORTH);
		add(rolagemLog, BorderLayout.CENTER);
		add(rolagemLista, BorderLayout.EAST);
		add(rodape, BorderLayout.SOUTH);

		StyledDocument doc = log.getStyledDocument();
		estiloNormal = doc.addStyle("normal", null);
		estiloSuspeita = doc.addStyle("suspeita", null);
		StyleConstants.setForeground(estiloSuspeita, new Color(190, 0, 0));
		StyleConstants.setBold(estiloSuspeita, true);
		estiloSistema = doc.addStyle("sistema", null);
		StyleConstants.setForeground(estiloSistema, Color.GRAY);
		StyleConstants.setItalic(estiloSistema, true);
		estiloErro = doc.addStyle("erro", null);
		StyleConstants.setForeground(estiloErro, new Color(200, 100, 0));

		atualizarRotuloPalavras();
		atualizarStatus();
		pack();
		setLocationRelativeTo(null);
	}

	/*
	 * Abre o ServerSocket e cria uma thread para cada usuário que se conectar.
	 */
	private void iniciarServidor() {
		Thread aceitador = new Thread(() -> {
			try (ServerSocket serverSocket = new ServerSocket(Config.PORTA_CHAT)) {
				registrar("Aguardando conexões na porta " + Config.PORTA_CHAT + "...", estiloSistema);
				while (true) {
					Socket socket = serverSocket.accept();
					new Conexao(socket).start();
				}
			} catch (IOException e) {
				SwingUtilities.invokeLater(() -> {
					JOptionPane.showMessageDialog(this,
							"Não foi possível abrir a porta " + Config.PORTA_CHAT + ".\n" + e.getMessage(),
							"Espião", JOptionPane.ERROR_MESSAGE);
					System.exit(1);
				});
			}
		});
		aceitador.setDaemon(true);
		aceitador.start();
	}

	/*
	 * Thread que atende um usuário: recebe o nome, depois cada mensagem enviada por ele.
	 */
	private class Conexao extends Thread {

		private final Socket socket;
		private DataOutputStream ostream;
		private String nome;

		Conexao(Socket socket) {
			this.socket = socket;
		}

		@Override
		public void run() {
			try (socket) {
				DataInputStream istream = new DataInputStream(socket.getInputStream());
				ostream = new DataOutputStream(socket.getOutputStream());

				/* A primeira mensagem do usuário é o nome com que ele quer entrar */
				String pedido = istream.readUTF().strip();
				String erro = entrar(this, pedido);
				if (erro != null) {
					enviar(Config.RESPOSTA_ERRO + erro);
					return;
				}

				/* As seguintes são mensagens do chat */
				while (true) {
					String texto = istream.readUTF();
					receberMensagem(this, texto);
				}
			} catch (IOException e) {
				// o usuário fechou a janela ou a conexão caiu
			} finally {
				if (nome != null) {
					sair(this);
				}
			}
		}

		/* Um usuário pode receber mensagens de várias threads, uma de cada vez */
		synchronized void enviar(String texto) throws IOException {
			ostream.writeUTF(texto);
			ostream.flush();
		}
	}

	/*
	 * Coloca o usuário no chat se o nome for válido e ainda não estiver em uso.
	 * Retorna o motivo da recusa ou null se ele entrou.
	 */
	private String entrar(Conexao conexao, String nome) throws IOException {
		if (nome.isEmpty() || nome.length() > 20) {
			return "O nome deve ter entre 1 e 20 caracteres.";
		}
		synchronized (conexoes) {
			for (Conexao outra : conexoes) {
				if (outra.nome.equalsIgnoreCase(nome)) {
					return "O nome \"" + nome + "\" já está em uso.";
				}
			}

			/*
			 * O OK é enviado antes de o usuário entrar na lista, para ser a primeira
			 * resposta que ele recebe (antes de qualquer mensagem do chat)
			 */
			conexao.enviar(Config.RESPOSTA_OK);
			conexao.nome = nome;
			conexoes.add(conexao);
		}
		SwingUtilities.invokeLater(() -> usuariosOnline.addElement(nome));
		String aviso = "*** " + nome + " entrou no chat (" + conexoes.size() + " online) ***";
		difundir(aviso);
		registrar(aviso, estiloSistema);
		return null;
	}

	private void sair(Conexao conexao) {
		conexoes.remove(conexao);
		SwingUtilities.invokeLater(() -> usuariosOnline.removeElement(conexao.nome));
		String aviso = "*** " + conexao.nome + " saiu do chat (" + conexoes.size() + " online) ***";
		difundir(aviso);
		registrar(aviso, estiloSistema);
	}

	/*
	 * Repassa a mensagem a todos os usuários e verifica se ela é suspeita.
	 */
	private void receberMensagem(Conexao origem, String texto) {
		texto = texto.strip();
		if (texto.isEmpty()) {
			return;
		}
		LocalDateTime agora = LocalDateTime.now();
		String linha = "[" + agora.format(HORA) + "] " + origem.nome + ": " + texto;

		difundir(linha);

		List<String> encontradas = suspeitasEm(texto);
		if (encontradas.isEmpty()) {
			registrar(linha, estiloNormal);
			return;
		}
		registrar(linha + "   << suspeitas: " + String.join(", ", encontradas) + " >>", estiloSuspeita);

		Notificacao notificacao = new Notificacao(agora.format(DATA_HORA), origem.nome, texto, encontradas);
		envios.submit(() -> notificar(notificacao));
	}

	/*
	 * Envia o texto a todos os usuários conectados.
	 * É synchronized para todos receberem as mensagens na mesma ordem.
	 */
	private synchronized void difundir(String texto) {
		for (Conexao conexao : conexoes) {
			try {
				conexao.enviar(texto);
			} catch (IOException e) {
				// a thread dessa conexão percebe a queda e remove o usuário
			}
		}
	}

	/*
	 * Retorna as palavras suspeitas presentes no texto, sem repetição.
	 * A comparação ignora maiúsculas e acentos e considera palavras inteiras.
	 */
	private List<String> suspeitasEm(String texto) {
		Set<String> suspeitas = palavrasSuspeitas;
		Set<String> encontradas = new LinkedHashSet<>();
		for (String palavra : normalizar(texto).split("[^\\p{L}\\p{N}]+")) {
			if (suspeitas.contains(palavra)) {
				encontradas.add(palavra);
			}
		}
		return List.copyOf(encontradas);
	}

	private static String normalizar(String texto) {
		String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		return semAcento.toLowerCase(Locale.ROOT);
	}

	/*
	 * Invoca remotamente o método notificar do objeto registrado no servidor de nomes.
	 * Roda na thread de envios.
	 */
	private void notificar(Notificacao notificacao) {
		try {
			obterNotificador().notificar(notificacao);
		} catch (Exception primeiraFalha) {

			/*
			 * A referência pode ser antiga (servidor reiniciado):
			 * procura o objeto de novo no servidor de nomes e tenta mais uma vez
			 */
			notificador = null;
			try {
				obterNotificador().notificar(notificacao);
			} catch (Exception e) {
				notificador = null;
				naoEntregues++;
				registrar("   Notificação NÃO entregue ao MOM: " + motivo(e), estiloErro);
				atualizarStatus();
				return;
			}
		}
		enviadas++;
		registrar("   Notificação enviada ao MOM por RMI.", estiloSistema);
		atualizarStatus();
	}

	/* Localiza o objeto remoto pelo nome, como no Naming.lookup do cliente RMI */
	private NotificadorItf obterNotificador() throws Exception {
		if (notificador == null) {
			notificador = (NotificadorItf) Naming.lookup(Config.urlRmi());
		}
		return notificador;
	}

	private static String motivo(Throwable e) {
		while (e.getCause() != null) {
			e = e.getCause();
		}
		return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : " - " + e.getMessage());
	}

	/*
	 * Lê as palavras do campo, normaliza e passa a usá-las nas próximas mensagens.
	 */
	private void aplicarPalavras() {
		Set<String> novas = new LinkedHashSet<>();
		for (String palavra : Arrays.asList(campoPalavras.getText().split(","))) {
			palavra = normalizar(palavra.strip());
			if (palavra.isEmpty()) {
				continue;
			}
			if (!palavra.matches("[\\p{L}\\p{N}]+")) {
				JOptionPane.showMessageDialog(this, "Palavra inválida: \"" + palavra
						+ "\". Use apenas letras e números, sem espaços.");
				return;
			}
			novas.add(palavra);
		}
		palavrasSuspeitas = Set.copyOf(novas);
		atualizarRotuloPalavras();
		registrar("Palavras suspeitas: " + (novas.isEmpty() ? "(nenhuma)" : String.join(", ", novas)),
				estiloSistema);
	}

	private void atualizarRotuloPalavras() {
		Set<String> palavras = palavrasSuspeitas;
		rotuloPalavras.setText("Monitorando: " + (palavras.isEmpty() ? "(nenhuma palavra)"
				: String.join(", ", palavras.stream().sorted().toList())));
	}

	private void atualizarStatus() {
		String texto = "Servidor RMI: " + Config.urlRmi()
				+ "   |   Notificações enviadas: " + enviadas
				+ "   |   Não entregues: " + naoEntregues;
		SwingUtilities.invokeLater(() -> rotuloStatus.setText(texto));
	}

	private void registrar(String texto, Style estilo) {
		SwingUtilities.invokeLater(() -> {
			StyledDocument doc = log.getStyledDocument();
			try {
				doc.insertString(doc.getLength(), texto + "\n", estilo);
			} catch (BadLocationException e) {
				// não acontece: a inserção é sempre no fim do documento
			}
			log.setCaretPosition(doc.getLength());
		});
	}
}
