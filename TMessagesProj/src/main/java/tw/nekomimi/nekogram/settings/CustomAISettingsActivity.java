package tw.nekomimi.nekogram.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.RecyclerListView;

import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.config.CellGroup;
import tw.nekomimi.nekogram.config.cell.AbstractConfigCell;
import tw.nekomimi.nekogram.config.cell.ConfigCellCustom;
import tw.nekomimi.nekogram.config.cell.ConfigCellDivider;
import tw.nekomimi.nekogram.config.cell.ConfigCellHeader;
import tw.nekomimi.nekogram.config.cell.ConfigCellSelectBox;
import tw.nekomimi.nekogram.config.cell.ConfigCellTextCheck;
import tw.nekomimi.nekogram.config.cell.ConfigCellTextInput;
import tw.nekomimi.nekogram.llm.custom.CustomAIClient;
import tw.nekomimi.nekogram.llm.custom.CustomAIConfig;

public class CustomAISettingsActivity extends BaseNekoXSettingsActivity {
    private static final int ROW_API_KEY = 970;
    private static final int ROW_TEST = 969;
    private static final int ROW_LOAD_MODELS = 968;
    private final CellGroup cellGroup = new CellGroup(this);
    private ListAdapter listAdapter;

    private final AbstractConfigCell enabled = cellGroup.appendCell(new ConfigCellTextCheck(NekoConfig.customAiEnabled));
    private final AbstractConfigCell provider = cellGroup.appendCell(new ConfigCellSelectBox(null, NekoConfig.customAiProvider,
            new String[]{"OpenAI-compatible API", "OpenRouter", "Groq", "DeepSeek", "Ollama"},
            new int[]{0, 1, 2, 3, 4}, null));
    private final AbstractConfigCell baseUrl = cellGroup.appendCell(new ConfigCellTextInput(getString(R.string.CustomAIBaseUrl), NekoConfig.customAiBaseUrl, "https://api.openai.com/v1", null));
    private final AbstractConfigCell model = cellGroup.appendCell(new ConfigCellTextInput(getString(R.string.CustomAIModel), NekoConfig.customAiModel, "model-id", null));
    private final AbstractConfigCell loadModels = cellGroup.appendCell(new ConfigCellCustom("CustomAILoadModels", ROW_LOAD_MODELS, true));
    private final AbstractConfigCell mode = cellGroup.appendCell(new ConfigCellSelectBox(null, NekoConfig.customAiMode,
            new String[]{getString(R.string.CustomAIModeAll), getString(R.string.CustomAIModeTranslate), getString(R.string.CustomAIModeRewrite)},
            new int[]{0, 1, 2}, null));
    private final AbstractConfigCell userPrompt = cellGroup.appendCell(new ConfigCellTextInput(getString(R.string.CustomAIUserPrompt), NekoConfig.customAiUserPrompt, "", null));
    private final AbstractConfigCell systemPrompt = cellGroup.appendCell(new ConfigCellTextInput(getString(R.string.CustomAISystemPrompt), NekoConfig.customAiSystemPrompt, "System instructions", null));
    private final AbstractConfigCell apiKey = cellGroup.appendCell(new ConfigCellCustom("CustomAIKey", ROW_API_KEY, true));
    private final AbstractConfigCell test = cellGroup.appendCell(new ConfigCellCustom("CustomAITest", ROW_TEST, true));
    private final AbstractConfigCell divider = cellGroup.appendCell(new ConfigCellDivider());

    @Override protected RecyclerListView.SelectionAdapter getListAdapter() { return listAdapter; }
    @Override protected CellGroup getCellGroup() { return cellGroup; }
    @Override protected String getSettingsPrefix() { return "customai"; }
    @Override public String getTitle() { return getString(R.string.CustomAISettings); }
    @Override public int getDrawable() { return R.drawable.msg_rocket; }

    @Override
    public View createView(Context context) {
        View view = super.createView(context);
        listAdapter = new ListAdapter(context);
        listView.setAdapter(listAdapter);
        setupDefaultListeners();
        cellGroup.callBackSettingsChanged = (key, value) -> {
            if (!NekoConfig.customAiProvider.getKey().equals(key)) return;
            String url = switch ((int) value) {
                case 1 -> "https://openrouter.ai/api/v1";
                case 2 -> "https://api.groq.com/openai/v1";
                case 3 -> "https://api.deepseek.com/v1";
                case 4 -> "https://ollama.com/api";
                default -> "https://api.openai.com/v1";
            };
            NekoConfig.customAiBaseUrl.setConfigString(url);
            listAdapter.notifyItemChanged(cellGroup.rows.indexOf(baseUrl));
        };
        return view;
    }

    @Override
    protected void onCustomCellClick(View view, int position, float x, float y) {
        if (position == cellGroup.rows.indexOf(apiKey)) showApiKeyDialog();
        else if (position == cellGroup.rows.indexOf(test)) testConnection();
        else if (position == cellGroup.rows.indexOf(loadModels)) loadModels();
    }

    private class ListAdapter extends BaseListAdapter {
        ListAdapter(Context context) { super(context); }
        @Override protected View onCreateCustomViewHolder(@NonNull ViewGroup parent, int viewType) {
            return viewType == ROW_API_KEY || viewType == ROW_TEST || viewType == ROW_LOAD_MODELS ? new TextSettingsCell(mContext) : null;
        }
        @Override protected void onBindCustomViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (!(holder.itemView instanceof TextSettingsCell cell)) return;
            if (position == cellGroup.rows.indexOf(apiKey)) {
                cell.setTextAndValue(getString(R.string.CustomAIApiKey),
                        CustomAIConfig.hasApiKey() ? getString(R.string.CustomAIKeySaved) : getString(R.string.CustomAIKeyNotSet),
                        cellGroup.needSetDivider(apiKey));
            } else if (position == cellGroup.rows.indexOf(test)) {
                cell.setTextAndValue(getString(R.string.CustomAITest), getString(R.string.CustomAITestHint),
                        cellGroup.needSetDivider(test));
            } else if (position == cellGroup.rows.indexOf(loadModels)) {
                cell.setTextAndValue(getString(R.string.CustomAILoadModels), getString(R.string.CustomAILoadModelsHint),
                        cellGroup.needSetDivider(loadModels));
            }
        }
    }

    private void showApiKeyDialog() {
        Context context = getParentActivity();
        if (context == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(context, getResourceProvider());
        builder.setTitle(getString(R.string.CustomAIApiKey));
        EditTextBoldCursor input = new EditTextBoldCursor(context);
        input.setTextSize(18);
        input.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
        input.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText, getResourceProvider()));
        input.setBackground(null);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setSingleLine(true);
        input.setHint(getString(R.string.CustomAIKeyHint));
        builder.setView(input);
        builder.setNegativeButton(getString(R.string.Cancel), null);
        builder.setNeutralButton(getString(R.string.CustomAIRemoveKey), (d, w) -> {
            CustomAIConfig.setApiKey("");
            if (listAdapter != null) listAdapter.notifyItemChanged(cellGroup.rows.indexOf(apiKey));
        });
        builder.setPositiveButton(getString(R.string.OK), (d, w) -> {
            String value = input.getText() == null ? "" : input.getText().toString().trim();
            if (!value.isEmpty()) CustomAIConfig.setApiKey(value);
            if (listAdapter != null) listAdapter.notifyItemChanged(cellGroup.rows.indexOf(apiKey));
        });
        showDialog(builder.create());
    }

    private void loadModels() {
        if (NekoConfig.customAiBaseUrl.String().trim().isEmpty()) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.CustomAIConfigureFirst)).show();
            return;
        }
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.CustomAILoadingModels)).show();
        Utilities.globalQueue.postRunnable(() -> {
            java.util.List<String> models = null;
            String error = null;
            try {
                models = CustomAIClient.fetchModels(NekoConfig.customAiBaseUrl.String(), CustomAIConfig.getApiKey());
            } catch (Exception e) {
                error = e.getMessage();
                FileLog.e(e);
            }
            final java.util.List<String> result = models;
            final String errorText = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (getParentActivity() == null) return;
                if (result == null || result.isEmpty()) {
                    new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                            .setTitle(getString(R.string.CustomAITestFailed))
                            .setMessage(errorText == null ? getString(R.string.CustomAILoadModelsFailed) : errorText)
                            .setPositiveButton(getString(R.string.OK), null)
                            .show();
                    return;
                }
                String[] items = result.toArray(new String[0]);
                new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                        .setTitle(getString(R.string.CustomAIModel))
                        .setItems(items, (dialog, which) -> {
                            NekoConfig.customAiModel.setConfigString(items[which]);
                            if (listAdapter != null) listAdapter.notifyItemChanged(cellGroup.rows.indexOf(model));
                        })
                        .setNegativeButton(getString(R.string.Cancel), null)
                        .show();
            });
        });
    }

    private void testConnection() {
        if (!CustomAIConfig.hasApiKey() || NekoConfig.customAiModel.String().trim().isEmpty()
                || NekoConfig.customAiBaseUrl.String().trim().isEmpty()) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.CustomAIConfigureFirst)).show();
            return;
        }
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.CustomAITesting)).show();
        Utilities.globalQueue.postRunnable(() -> {
            String error = null;
            try {
                CustomAIClient.generate(NekoConfig.customAiBaseUrl.String(), CustomAIConfig.getApiKey(),
                        NekoConfig.customAiModel.String(), NekoConfig.customAiSystemPrompt.String(),
                        "Reply with the single word OK.");
            } catch (Exception e) {
                error = e.getMessage();
                FileLog.e(e);
            }
            final String result = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (getParentActivity() == null) return;
                new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                        .setTitle(getString(result == null ? R.string.CustomAITestSuccess : R.string.CustomAITestFailed))
                        .setMessage(result == null ? getString(R.string.CustomAITestSuccessText) : result)
                        .setPositiveButton(getString(R.string.OK), null)
                        .show();
            });
        });
    }
}
