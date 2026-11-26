package chat;

import java.io.Serializable;
import java.util.List;

/*
 * Mensagem suspeita detectada pelo Espião.
 * É Serializable porque viaja por valor como parâmetro da chamada RMI.
 */
public record Notificacao(String horario, String usuario, String mensagem, List<String> palavras)
		implements Serializable {
}
