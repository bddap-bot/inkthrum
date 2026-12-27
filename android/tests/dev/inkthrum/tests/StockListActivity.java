package dev.inkthrum.tests;

/** Plain framework list used only as an emulator rendering reference. */
public final class StockListActivity extends android.app.Activity {
    @Override public void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        int count = getIntent().getIntExtra("count", 40);
        if (count < 20 || count > 200) throw new IllegalArgumentException("Reference row count");
        String[] labels = new String[count];
        for (int i = 0; i < count; i++) {
            labels[i] = String.format(java.util.Locale.ROOT, "Reference entry %02d", i + 1);
        }
        android.widget.ListView list = new android.widget.ListView(this);
        list.setContentDescription("Stock list reference");
        list.setAdapter(new android.widget.ArrayAdapter<String>(
                this, android.R.layout.simple_list_item_1, labels));
        setContentView(list);
    }
}
