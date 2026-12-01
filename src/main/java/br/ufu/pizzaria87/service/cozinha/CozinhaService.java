package br.ufu.pizzaria87.service.cozinha;

import br.ufu.pizzaria87.model.Funcionario;
import br.ufu.pizzaria87.model.ItemPedido;
import br.ufu.pizzaria87.model.Pedido;
import br.ufu.pizzaria87.repository.PedidoRepository;
import br.ufu.pizzaria87.service.garcom.PedidoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/**
 * UC003 / H6 – Gerenciar Pedidos na Cozinha (KDS).
 * Regras: PENDENTE -> EM_PREPARO -> PRONTO; CANCELADO nunca aparece;
 * ao ficar PRONTO (ou ao sinalizar falta) o garçom responsável é notificado.
 */
@Service
public class CozinhaService {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final int TAMANHO_MAXIMO_INGREDIENTE = 100;

    private final PedidoRepository pedidoRepository;
    private final NotificacaoService notificacaoService;

    public CozinhaService(PedidoRepository pedidoRepository, NotificacaoService notificacaoService) {
        this.pedidoRepository = pedidoRepository;
        this.notificacaoService = notificacaoService;
    }

    // ------------------------------------------------------------------
    // Modelos de tela (montados dentro da transação: sem lazy loading na view)
    // ------------------------------------------------------------------

    public record ItemKds(String nome, int quantidade, String observacao) {
    }

    public record CardKds(Long id,
                          Integer numeroFicha,
                          String hora,
                          long minutosEspera,
                          List<ItemKds> itens,
                          String garcom,
                          boolean contaFechada) {
    }

    public record Kds(List<CardKds> pendentes, List<CardKds> emPreparo, List<CardKds> prontos) {
    }

    /** Resultado de uma ação, exibido em modal na tela da cozinha. */
    public record Resultado(String titulo, String mensagem) {
    }

    // ------------------------------------------------------------------
    // Consulta
    // ------------------------------------------------------------------

    /**
     * Três colunas em ordem cronológica de chegada (dataHora crescente), sem cancelados.
     * Pendentes e Em Preparo aparecem mesmo que a conta já tenha sido fechada (o preparo
     * ainda é necessário); Prontos só aparecem enquanto o atendimento está aberto,
     * para a coluna não crescer indefinidamente.
     */
    @Transactional(readOnly = true)
    public Kds montarKds() {
        LocalDateTime agora = LocalDateTime.now();
        return new Kds(
                converter(pedidoRepository.findByStatusPedidoOrderByDataHoraAsc(PedidoService.STATUS_PENDENTE), agora),
                converter(pedidoRepository.findByStatusPedidoOrderByDataHoraAsc(PedidoService.STATUS_EM_PREPARO), agora),
                converter(pedidoRepository.findByStatusPedidoAndAtendimento_DataFechamentoIsNullOrderByDataHoraAsc(
                        PedidoService.STATUS_PRONTO), agora));
    }

    private List<CardKds> converter(List<Pedido> pedidos, LocalDateTime agora) {
        return pedidos.stream()
                .sorted(Comparator.comparing(Pedido::getDataHora))
                .map(p -> new CardKds(
                        p.getId(),
                        p.getAtendimento().getFicha().getNumeroFicha(),
                        p.getDataHora().format(HORA),
                        Math.max(0, Duration.between(p.getDataHora(), agora).toMinutes()),
                        p.getItens().stream().map(this::converterItem).toList(),
                        p.getFuncionario() != null ? p.getFuncionario().getNome() : "",
                        p.getAtendimento().getDataFechamento() != null))
                .toList();
    }

    private ItemKds converterItem(ItemPedido item) {
        String obs = item.getObservacao() != null && !item.getObservacao().isBlank()
                ? item.getObservacao().trim() : null;
        return new ItemKds(item.getItemCardapio().getNome(), item.getQuantidade(), obs);
    }

    // ------------------------------------------------------------------
    // Ações da cozinha
    // ------------------------------------------------------------------

    /** PENDENTE -> EM_PREPARO. */
    @Transactional
    public Resultado iniciarPreparo(Long pedidoId) {
        Pedido pedido = buscar(pedidoId);
        exigirStatus(pedido, PedidoService.STATUS_PENDENTE, "iniciar o preparo");
        pedido.setStatusPedido(PedidoService.STATUS_EM_PREPARO);
        pedidoRepository.save(pedido);
        return new Resultado("Preparo iniciado", "O pedido #" + pedido.getId() + " agora está Em Preparo.");
    }

    /** EM_PREPARO -> PRONTO e gera a notificação PEDIDO_PRONTO para o garçom responsável. */
    @Transactional
    public Resultado marcarPronto(Long pedidoId) {
        Pedido pedido = buscar(pedidoId);
        exigirStatus(pedido, PedidoService.STATUS_EM_PREPARO, "marcar como pronto");
        pedido.setStatusPedido(PedidoService.STATUS_PRONTO);
        pedidoRepository.save(pedido);
        Funcionario garcom = notificacaoService.notificarPedidoPronto(pedido);
        return new Resultado("Pedido pronto",
                "O garçom " + garcom.getNome() + " foi notificado para retirar o pedido.");
    }

    /** Extensão 3a do UC003: grava a notificação FALTA_INGREDIENTE; o status do pedido não muda. */
    @Transactional
    public Resultado sinalizarFaltaIngrediente(Long pedidoId, String ingrediente) {
        String texto = ingrediente == null ? "" : ingrediente.trim();
        if (texto.isEmpty()) {
            throw new IllegalArgumentException("Informe qual ingrediente está em falta.");
        }
        if (texto.length() > TAMANHO_MAXIMO_INGREDIENTE) {
            throw new IllegalArgumentException("Descreva o ingrediente em até "
                    + TAMANHO_MAXIMO_INGREDIENTE + " caracteres.");
        }
        Pedido pedido = buscar(pedidoId);
        if (!PedidoService.STATUS_PENDENTE.equals(pedido.getStatusPedido())
                && !PedidoService.STATUS_EM_PREPARO.equals(pedido.getStatusPedido())) {
            throw new IllegalArgumentException("Só é possível sinalizar falta em pedidos Pendentes ou Em Preparo "
                    + "(status atual: " + PedidoService.rotuloStatus(pedido.getStatusPedido()) + ").");
        }
        Funcionario garcom = notificacaoService.notificarFaltaIngrediente(pedido, texto);
        return new Resultado("Garçom notificado",
                garcom.getNome() + " recebeu o aviso de falta de ingrediente.");
    }

    // ------------------------------------------------------------------
    // Apoio
    // ------------------------------------------------------------------

    private Pedido buscar(Long id) {
        return pedidoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Pedido não encontrado."));
    }

    /** Protege contra telas desatualizadas (ex.: o garçom cancelou o pedido enquanto a cozinha olhava a fila). */
    private void exigirStatus(Pedido pedido, String esperado, String acao) {
        if (!esperado.equals(pedido.getStatusPedido())) {
            throw new IllegalArgumentException("Não foi possível " + acao + " do pedido #" + pedido.getId()
                    + ": ele está " + PedidoService.rotuloStatus(pedido.getStatusPedido())
                    + ". A fila foi atualizada.");
        }
    }
}
