package br.ufu.pizzaria87.controller.cozinha;

import br.ufu.pizzaria87.controller.LoginController;
import br.ufu.pizzaria87.service.cozinha.CozinhaService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * UC003 / H6 – painel Kanban (KDS) da cozinha.
 * O acesso é restrito a COZINHEIRO/ADMINISTRADOR pelo SecurityInterceptor (/cozinha/**).
 */
@Controller
@RequestMapping("/cozinha")
public class CozinhaController {

    private static final String KDS = "redirect:/cozinha/kds";

    private final CozinhaService cozinhaService;

    public CozinhaController(CozinhaService cozinhaService) {
        this.cozinhaService = cozinhaService;
    }

    @GetMapping("/kds")
    public String kds(Model model, HttpSession session) {
        model.addAttribute("usuarioLogado", session.getAttribute(LoginController.SESSAO_FUNCIONARIO));
        model.addAttribute("kds", cozinhaService.montarKds());
        return "cozinha/kds";
    }

    @PostMapping("/pedidos/{id}/iniciar")
    public String iniciarPreparo(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            registrar(redirectAttributes, cozinhaService.iniciarPreparo(id));
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("erro", e.getMessage());
        }
        return KDS;
    }

    @PostMapping("/pedidos/{id}/pronto")
    public String marcarPronto(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            registrar(redirectAttributes, cozinhaService.marcarPronto(id));
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("erro", e.getMessage());
        }
        return KDS;
    }

    @PostMapping("/pedidos/{id}/falta")
    public String sinalizarFalta(@PathVariable Long id,
                                 @RequestParam(required = false) String ingrediente,
                                 RedirectAttributes redirectAttributes) {
        try {
            registrar(redirectAttributes, cozinhaService.sinalizarFaltaIngrediente(id, ingrediente));
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("erro", e.getMessage());
        }
        return KDS;
    }

    private void registrar(RedirectAttributes redirectAttributes, CozinhaService.Resultado resultado) {
        redirectAttributes.addFlashAttribute("modalTitulo", resultado.titulo());
        redirectAttributes.addFlashAttribute("modalMensagem", resultado.mensagem());
    }
}
