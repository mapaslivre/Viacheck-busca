// License: GPL-2.0-or-later
package org.openstreetmap.josm.plugins.viacheck;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.WindowConstants;
import javax.swing.table.AbstractTableModel;

import org.openstreetmap.josm.actions.AutoScaleAction;
import org.openstreetmap.josm.command.ChangePropertyCommand;
import org.openstreetmap.josm.command.Command;
import org.openstreetmap.josm.command.SequenceCommand;
import org.openstreetmap.josm.data.UndoRedoHandler;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.OsmPrimitive;
import org.openstreetmap.josm.gui.MainApplication;

/**
 * Revisão das correções em lote: nada é alterado até o mapeador marcar o que quer aplicar. Os objetos ficam
 * selecionados no mapa; clicar numa linha seleciona e dá zoom naquele objeto. O valor novo pode ser editado.
 */
final class ReviewDialog extends JFrame {
    private static final long serialVersionUID = 1L;

    /** Uma correção proposta para um objeto. */
    static final class Item {
        final OsmPrimitive primitive;
        final String label;
        final String key;
        final String current;
        /** Novo valor da tag {@link #key}; nulo = remover a tag. */
        String newValue;
        final String extraKey;
        final String extraValue;
        final String note;
        final transient Object ref;
        boolean apply = true;

        Item(OsmPrimitive primitive, String label, String key, String current, String newValue,
             String extraKey, String extraValue, String note, Object ref) {
            this.primitive = primitive;
            this.label = label;
            this.key = key;
            this.current = current;
            this.newValue = newValue;
            this.extraKey = extraKey;
            this.extraValue = extraValue;
            this.note = note;
            this.ref = ref;
        }

        String alsoText() {
            return extraKey == null ? "" : "+ " + extraKey + "=" + extraValue;
        }
    }

    private final transient List<Item> items;
    private final transient Consumer<List<Item>> onApplied;
    private final Model model = new Model();
    private final JTable table = new JTable(model);
    private final JLabel status = new JLabel(" ");
    private final JCheckBox zoom = new JCheckBox("Dar zoom ao clicar numa linha", true);
    private final String undoName;

    ReviewDialog(String title, String undoName, List<Item> items, Consumer<List<Item>> onApplied) {
        super(title);
        this.items = new ArrayList<>(items);
        this.onApplied = onApplied;
        this.undoName = undoName;
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        JLabel help = new JLabel("<html><body style='width:1050px'><b>Revise antes de aplicar.</b> Nada foi alterado ainda. Marque as correções que quer aplicar, "
                + "edite o \"Novo valor\" se precisar (duplo clique) e clique em <b>Aplicar marcados</b>. Os objetos estão "
                + "selecionados no mapa; clique numa linha para ver o objeto e suas etiquetas no JOSM. "
                + "Depois de aplicar, confira de novo e só então envie ao OSM (Ctrl+Z desfaz).</body></html>");
        help.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 8, 6, 8));

        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setAutoCreateRowSorter(true);
        int[] widths = {60, 70, 110, 220, 220, 190, 330};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showSelectedOnMap();
            }
        });

        JButton markAll = new JButton("Marcar todos");
        JButton unmarkAll = new JButton("Desmarcar todos");
        JButton selectAll = new JButton("Selecionar todos no mapa");
        JButton apply = new JButton("Aplicar marcados");
        JButton close = new JButton("Fechar");
        apply.setBackground(new Color(0x1B7F3B));
        apply.setForeground(Color.WHITE);
        apply.setOpaque(true);
        apply.setFont(apply.getFont().deriveFont(Font.BOLD, 14f));
        apply.setPreferredSize(new Dimension(190, 36));
        markAll.addActionListener(e -> setAll(true));
        unmarkAll.addActionListener(e -> setAll(false));
        selectAll.addActionListener(e -> selectOnMap(allPrimitives()));
        apply.addActionListener(e -> applyChecked());
        close.addActionListener(e -> dispose());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        buttons.add(apply);
        buttons.add(markAll);
        buttons.add(unmarkAll);
        buttons.add(selectAll);
        buttons.add(zoom);
        buttons.add(close);

        JPanel south = new JPanel(new BorderLayout());
        south.add(buttons, BorderLayout.NORTH);
        south.add(status, BorderLayout.SOUTH);
        status.setBorder(javax.swing.BorderFactory.createEmptyBorder(2, 8, 6, 8));

        getContentPane().add(help, BorderLayout.NORTH);
        getContentPane().add(new JScrollPane(table), BorderLayout.CENTER);
        getContentPane().add(south, BorderLayout.SOUTH);
        setSize(1150, 520);
        setLocationRelativeTo(null);
        updateStatus("");
    }

    private List<OsmPrimitive> allPrimitives() {
        List<OsmPrimitive> out = new ArrayList<>();
        for (Item it : items) {
            if (!out.contains(it.primitive)) {
                out.add(it.primitive);
            }
        }
        return out;
    }

    private static void selectOnMap(List<OsmPrimitive> prims) {
        DataSet ds = MainApplication.getLayerManager().getEditDataSet();
        if (ds != null && !prims.isEmpty()) {
            ds.setSelected(prims);
            AutoScaleAction.zoomTo(prims);
        }
    }

    private void showSelectedOnMap() {
        int[] rows = table.getSelectedRows();
        if (rows.length == 0) {
            return;
        }
        List<OsmPrimitive> prims = new ArrayList<>();
        for (int r : rows) {
            OsmPrimitive p = items.get(table.convertRowIndexToModel(r)).primitive;
            if (!prims.contains(p)) {
                prims.add(p);
            }
        }
        DataSet ds = MainApplication.getLayerManager().getEditDataSet();
        if (ds != null) {
            ds.setSelected(prims);
            if (zoom.isSelected()) {
                AutoScaleAction.zoomTo(prims);
            }
        }
    }

    private void setAll(boolean value) {
        for (Item it : items) {
            it.apply = value;
        }
        model.fireTableDataChanged();
        updateStatus("");
    }

    private void updateStatus(String extra) {
        int marked = 0;
        for (Item it : items) {
            if (it.apply) {
                marked++;
            }
        }
        status.setText(items.size() + " correção(ões) proposta(s), " + marked + " marcada(s)." + (extra.isEmpty() ? "" : " " + extra));
    }

    private void applyChecked() {
        if (table.isEditing()) {
            table.getCellEditor().stopCellEditing();
        }
        DataSet ds = MainApplication.getLayerManager().getEditDataSet();
        if (ds == null) {
            updateStatus("Sem camada de dados ativa.");
            return;
        }
        List<Command> cmds = new ArrayList<>();
        List<Item> applied = new ArrayList<>();
        int stale = 0;
        for (Item it : items) {
            if (!it.apply) {
                continue;
            }
            OsmPrimitive p = it.primitive;
            String now = p.get(it.key);
            if (p.isDeleted() || p.isIncomplete() || !it.current.equals(now == null ? "" : now)) {
                stale++; // mudou depois da busca: não sobrescreve
                continue;
            }
            Map<String, String> tags = new LinkedHashMap<>();
            tags.put(it.key, it.newValue == null || it.newValue.trim().isEmpty() ? null : it.newValue.trim());
            if (it.extraKey != null) {
                tags.put(it.extraKey, it.extraValue);
            }
            cmds.add(new ChangePropertyCommand(Collections.singleton(p), tags));
            applied.add(it);
        }
        if (cmds.isEmpty()) {
            updateStatus(stale > 0 ? stale + " objeto(s) já estavam diferentes e foram preservados." : "Nada marcado para aplicar.");
            return;
        }
        UndoRedoHandler.getInstance().add(new SequenceCommand(undoName + " (" + cmds.size() + ")", cmds));
        List<OsmPrimitive> prims = new ArrayList<>();
        for (Item it : applied) {
            prims.add(it.primitive);
        }
        ds.setSelected(prims);
        items.removeAll(applied);
        model.fireTableDataChanged();
        onApplied.accept(applied);
        updateStatus(applied.size() + " aplicada(s) no JOSM e mantidas selecionadas no mapa: confira as etiquetas e envie ao OSM"
                + (stale > 0 ? "; " + stale + " preservada(s) por terem mudado" : "") + ".");
    }

    private final class Model extends AbstractTableModel {
        private static final long serialVersionUID = 1L;
        private final String[] cols = {"Aplicar", "Objeto", "Tag", "Valor atual", "Novo valor (editável)", "Também", "Observação"};

        @Override
        public int getRowCount() {
            return items.size();
        }

        @Override
        public int getColumnCount() {
            return cols.length;
        }

        @Override
        public String getColumnName(int c) {
            return cols[c];
        }

        @Override
        public Class<?> getColumnClass(int c) {
            return c == 0 ? Boolean.class : String.class;
        }

        @Override
        public boolean isCellEditable(int r, int c) {
            return c == 0 || c == 4;
        }

        @Override
        public Object getValueAt(int r, int c) {
            Item it = items.get(r);
            switch (c) {
                case 0:
                    return it.apply;
                case 1:
                    return it.label;
                case 2:
                    return it.key;
                case 3:
                    return it.current;
                case 4:
                    return it.newValue == null ? "(remover a tag)" : it.newValue;
                case 5:
                    return it.alsoText();
                default:
                    return it.note == null ? "" : it.note;
            }
        }

        @Override
        public void setValueAt(Object v, int r, int c) {
            Item it = items.get(r);
            if (c == 0) {
                it.apply = Boolean.TRUE.equals(v);
            } else if (c == 4) {
                String s = String.valueOf(v);
                if (!s.equals("(remover a tag)")) {
                    it.newValue = s;
                }
            }
            fireTableRowsUpdated(r, r);
            updateStatus("");
        }
    }
}
