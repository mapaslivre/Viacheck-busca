// License: GPL-2.0-or-later
package org.openstreetmap.josm.plugins.viacheck;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;

import javax.swing.JMenu;

import org.openstreetmap.josm.actions.JosmAction;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.MainMenu;
import org.openstreetmap.josm.plugins.Plugin;
import org.openstreetmap.josm.plugins.PluginInformation;
import org.openstreetmap.josm.tools.Shortcut;

/**
 * ViaCheck-Busca(Overpass)v1.0.
 * Menu "ViaCheck-Busca" na barra de menus: a busca por estado e município (Brasil) e, logo abaixo, o "Sobre".
 */
public class ViaCheckPlugin extends Plugin {

    private static final String PLUGIN_NAME = "ViaCheck-Busca(Overpass)v1.0";

    private OverpassDialog overpassDialog;

    public ViaCheckPlugin(PluginInformation info) {
        super(info);
        // Menu próprio "ViaCheck-Busca" na barra de menus, antes de "Ajuda":
        // primeiro a busca, logo abaixo o "Sobre".
        MainMenu menuBar = MainApplication.getMenu();
        JMenu menu = new JMenu("ViaCheck-Busca");
        MainMenu.add(menu, new SearchAction());
        menu.addSeparator();
        MainMenu.add(menu, new AboutAction());
        int pos = Math.max(0, menuBar.getMenuCount() - 1);
        menuBar.add(menu, pos);
        menuBar.revalidate();
        menuBar.repaint();
    }

    /** Item "Sobre o ViaCheck-Busca..." do menu ViaCheck-Busca. */
    private static final class AboutAction extends JosmAction {
        private static final long serialVersionUID = 1L;

        AboutAction() {
            super("Sobre o ViaCheck-Busca...", (String) null,
                    "Desenvolvedor, contato e licença do plugin",
                    Shortcut.registerShortcut("tools:viacheck-sobre", "Ferramentas: Sobre o ViaCheck-Busca",
                            KeyEvent.CHAR_UNDEFINED, Shortcut.NONE),
                    false);
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            AboutDialog.show(MainApplication.getMainFrame());
        }

        @Override
        protected void updateEnabledState() {
            setEnabled(true);
        }
    }

    private final class SearchAction extends JosmAction {
        private static final long serialVersionUID = 1L;

        SearchAction() {
            super(PLUGIN_NAME, (String) null,
                    "Procura problemas de nomes de vias do Brasil por estado ou município (Overpass) e abre as vias no JOSM ou no iD",
                    Shortcut.registerShortcut("tools:viacheck-busca", "Ferramentas: " + PLUGIN_NAME,
                            KeyEvent.VK_B, Shortcut.ALT_CTRL_SHIFT),
                    false);
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            if (overpassDialog == null) {
                overpassDialog = new OverpassDialog();
            }
            overpassDialog.setExtendedState(java.awt.Frame.NORMAL);
            overpassDialog.setVisible(true);
            overpassDialog.toFront();
        }

        @Override
        protected void updateEnabledState() {
            setEnabled(true);
        }
    }
}
