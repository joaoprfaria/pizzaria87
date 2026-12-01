package br.ufu.pizzaria87.service.cozinha;

import br.ufu.pizzaria87.model.Funcionario;
import br.ufu.pizzaria87.model.Notificacao;
import br.ufu.pizzaria87.model.Pedido;
import br.ufu.pizzaria87.repository.NotificacaoRepository;
import br.ufu.pizzaria87.service.garcom.NotificacaoGarcomService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Geração de notificações da cozinha para o salão (UC003).
 * O sino do garçom (NotificacaoGarcomService) apenas lê o que é gravado aqui.
 */
@Service
public class NotificacaoService {

    public static final String TIPO_PEDIDO_PRONTO = NotificacaoGarcomService.TIPO_PEDIDO_PRONTO;
    public static final String TIPO_FALTA_INGREDIENTE = NotificacaoGarcomService.TIPO_FALTA_INGREDIENTE;

    private final NotificacaoRepository notificacaoRepository;

    public NotificacaoService(NotificacaoRepository notificacaoRepository) {
        this.notificacaoRepository = notificacaoRepository;
    }

    /** Notifica o garçom responsável que o pedido está pronto para retirada. Retorna quem foi notificado. */
    public Funcionario notificarPedidoPronto(Pedido pedido) {
        Funcionario destino = resolverGarcomResponsavel(pedido);
        notificacaoRepository.save(new Notificacao(
                TIPO_PEDIDO_PRONTO,
                "Retirar na cozinha",
                LocalDateTime.now(),
                pedido,
                destino));
        return destino;
    }

    /** Notifica o garçom responsável que falta um ingrediente para o pedido. Retorna quem foi notificado. */
    public Funcionario notificarFaltaIngrediente(Pedido pedido, String ingrediente) {
        Funcionario destino = resolverGarcomResponsavel(pedido);
        notificacaoRepository.save(new Notificacao(
                TIPO_FALTA_INGREDIENTE,
                "Ingrediente em falta: " + ingrediente,
                LocalDateTime.now(),
                pedido,
                destino));
        return destino;
    }

    /**
     * Destinatário: o garçom que registrou o pedido. Se ele estiver desativado,
     * cai para o garçom que abriu o atendimento.
     */
    Funcionario resolverGarcomResponsavel(Pedido pedido) {
        Funcionario lancou = pedido.getFuncionario();
        if (lancou != null && !Boolean.FALSE.equals(lancou.getAtivo())) {
            return lancou;
        }
        if (pedido.getAtendimento() != null && pedido.getAtendimento().getFuncionarioAbertura() != null) {
            return pedido.getAtendimento().getFuncionarioAbertura();
        }
        return lancou;
    }
}
