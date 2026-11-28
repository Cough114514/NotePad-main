/*
 * Copyright (C) 2007 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.example.android.notepad;

import com.example.android.notepad.NotePad;

import android.app.AlertDialog;
import android.app.ListActivity;
import android.app.SearchManager;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.ContextMenu;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ContextMenu.ContextMenuInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.SearchView;
import android.widget.SimpleCursorAdapter;
import android.widget.Spinner;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;


/**
 * Displays a list of notes. Will display notes from the {@link Uri}
 * provided in the incoming Intent if there is one, otherwise it defaults to displaying the
 * contents of the {@link NotePadProvider}.
 */
public class NotesList extends ListActivity {

    private static final String TAG = "NotesList";

    /** 查询列：_ID + title + 修改时间戳 */
    private static final String[] PROJECTION = new String[] {
            NotePad.Notes._ID, // 0
            NotePad.Notes.COLUMN_NAME_TITLE, // 1
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, // 2
    };

    /** 标题列索引 */
    private static final int COLUMN_INDEX_TITLE = 1;

    /** 时间戳显示格式 */
    private static final SimpleDateFormat DATE_FORMAT =
            new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

    /** 当前 adapter */
    private SimpleCursorAdapter mAdapter;

    /** 当前排序方式（SQL ORDER BY 字符串），默认按修改时间倒序 */
    private String mSortOrder = NotePad.Notes.DEFAULT_SORT_ORDER;

    /** 当前搜索条件（非搜索模式下为 null） */
    private String mCurrentSelection = null;
    private String[] mCurrentSelectionArgs = null;

    /** 6 种排序选项对应的 SQL ORDER BY */
    private static final String[] SORT_ORDERS = {
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " ASC",   // 0 时间正序
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " DESC",  // 1 时间倒序
            NotePad.Notes.COLUMN_NAME_TITLE + " COLLATE NOCASE ASC",   // 2 标题首字母正序
            NotePad.Notes.COLUMN_NAME_TITLE + " COLLATE NOCASE DESC",  // 3 标题首字母倒序
            "LENGTH(" + NotePad.Notes.COLUMN_NAME_NOTE + ") ASC",      // 4 大小正序
            "LENGTH(" + NotePad.Notes.COLUMN_NAME_NOTE + ") DESC",     // 5 大小倒序
    };

    /** 排序对话框显示文字 */
    private static final int SORT_TIME_ASC = 0;
    private static final int SORT_TIME_DESC = 1;
    private static final int SORT_TITLE_ASC = 2;
    private static final int SORT_TITLE_DESC = 3;
    private static final int SORT_SIZE_ASC = 4;
    private static final int SORT_SIZE_DESC = 5;

    /**
     * onCreate is called when Android starts this Activity from scratch.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 用自定义布局替换 ListActivity 默认布局（排序条 + ListView）
        setContentView(R.layout.notes_list_layout);

        setDefaultKeyMode(DEFAULT_KEYS_SHORTCUT);

        Intent intent = getIntent();
        if (intent.getData() == null) {
            intent.setData(NotePad.Notes.CONTENT_URI);
        }

        getListView().setOnCreateContextMenuListener(this);

        // 强制 ListView 背景为纯黑（Holo.Light 默认浅底会从卡片间距露出来）
        getListView().setBackgroundColor(Color.BLACK);
        getListView().setCacheColorHint(Color.BLACK);

        // 初始化顶部排序 Spinner
        initSortSpinner();

        // 根据 intent action 决定是查全部还是搜索
        if (Intent.ACTION_SEARCH.equals(intent.getAction())) {
            String query = intent.getStringExtra(SearchManager.QUERY);
            doSearch(query);
        } else {
            reloadNotes(null, null, mSortOrder);
        }
    }

    /** 顶部排序 Spinner 初始化 */
    private void initSortSpinner() {
        Spinner spinner = (Spinner) findViewById(R.id.sort_spinner);
        final String[] labels = getResources().getStringArray(R.array.sort_options_labels);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);

        // 定位 mSortOrder 对应的 index
        int currentIdx = 0;
        for (int i = 0; i < SORT_ORDERS.length; i++) {
            if (SORT_ORDERS[i].equals(mSortOrder)) {
                currentIdx = i;
                break;
            }
        }
        spinner.setSelection(currentIdx);

        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                mSortOrder = SORT_ORDERS[position];
                reloadNotes(mCurrentSelection, mCurrentSelectionArgs, mSortOrder);
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });

        // 右侧切换按钮 — 快速翻转 ASC/DESC
        ImageButton toggle = (ImageButton) findViewById(R.id.sort_toggle);
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 从当前 SORT_ORDERS 里找到 mSortOrder 的 index，然后翻 ±1（同字段的另一个方向）
                int idx = -1;
                for (int i = 0; i < SORT_ORDERS.length; i++) {
                    if (SORT_ORDERS[i].equals(mSortOrder)) { idx = i; break; }
                }
                if (idx >= 0) {
                    // ASC↔DESC：0↔1, 2↔3, 4↔5
                    int pair = idx % 2 == 0 ? idx + 1 : idx - 1;
                    mSortOrder = SORT_ORDERS[pair];
                    // 同步 Spinner 选中（触发 onItemSelected → 自动 reloadNotes）
                    Spinner sp = (Spinner) findViewById(R.id.sort_spinner);
                    sp.setSelection(pair);
                }
            }
        });
    }

    /**
     * 按标题或内容模糊搜索
     */
    private void doSearch(String query) {
        if (TextUtils.isEmpty(query)) {
            reloadNotes(null, null, mSortOrder);
            return;
        }
        String kw = "%" + query.trim() + "%";
        String selection = NotePad.Notes.COLUMN_NAME_TITLE + " LIKE ? OR "
                + NotePad.Notes.COLUMN_NAME_NOTE + " LIKE ?";
        reloadNotes(selection, new String[]{ kw, kw }, mSortOrder);
    }

    /**
     * 用 selection / selectionArgs / sortOrder 重新查询并刷新列表
     */
    private void reloadNotes(String selection, String[] selectionArgs, String sortOrder) {
        mCurrentSelection = selection;
        mCurrentSelectionArgs = selectionArgs;

        Cursor cursor = managedQuery(
                getIntent().getData(),
                PROJECTION,
                selection,
                selectionArgs,
                sortOrder
        );

        String[] dataColumns = {
                NotePad.Notes.COLUMN_NAME_TITLE,
                NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE
        };
        int[] viewIDs = { R.id.text1, R.id.text2 };

        final Uri baseUri = getIntent().getData();

        mAdapter = new SimpleCursorAdapter(
                this,
                R.layout.noteslist_item,
                cursor,
                dataColumns,
                viewIDs
        ) {
            @Override
            public void setViewText(TextView v, String text) {
                if (v.getId() == R.id.text2) {
                    // 时间戳列：long → yyyy-MM-dd HH:mm
                    try {
                        long ts = Long.parseLong(text);
                        v.setText(DATE_FORMAT.format(new Date(ts)));
                    } catch (NumberFormatException e) {
                        v.setText(text);
                    }
                } else {
                    super.setViewText(v, text);
                }
            }

            @Override
            public void bindView(View view, Context context, Cursor cursor) {
                super.bindView(view, context, cursor);

                // 从 cursor 读真实 _ID（搜索排序后 position ≠ _ID）
                long id = cursor.getLong(
                        cursor.getColumnIndexOrThrow(NotePad.Notes._ID));
                final Uri noteUri = ContentUris.withAppendedId(baseUri, id);

                ImageButton editBtn = (ImageButton) view.findViewById(R.id.icon_edit);
                ImageButton deleteBtn = (ImageButton) view.findViewById(R.id.icon_delete);

                editBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(Intent.ACTION_EDIT, noteUri));
                    }
                });

                deleteBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        getContentResolver().delete(noteUri, null, null);
                    }
                });
            }
        };

        setListAdapter(mAdapter);
    }

    /**
     * Called when the user clicks the device's Menu button the first time for
     * this Activity.
     */
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_options_menu, menu);

        // 绑定 SearchView
        MenuItem searchItem = menu.findItem(R.id.menu_search);
        SearchView searchView = (SearchView) searchItem.getActionView();
        if (searchView != null) {
            SearchManager sm = (SearchManager) getSystemService(Context.SEARCH_SERVICE);
            searchView.setSearchableInfo(
                    sm.getSearchableInfo(new ComponentName(this, NotesList.class)));
            searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override
                public boolean onQueryTextSubmit(String query) {
                    doSearch(query);
                    return true;
                }
                @Override
                public boolean onQueryTextChange(String newText) {
                    if (TextUtils.isEmpty(newText)) {
                        reloadNotes(null, null, mSortOrder);
                    } else {
                        doSearch(newText);
                    }
                    return true;
                }
            });
            searchView.setOnCloseListener(new SearchView.OnCloseListener() {
                @Override
                public boolean onClose() {
                    reloadNotes(null, null, mSortOrder);
                    return false;
                }
            });
        }

        Intent intent = new Intent(null, getIntent().getData());
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);

        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        super.onPrepareOptionsMenu(menu);

        ClipboardManager clipboard = (ClipboardManager)
                getSystemService(Context.CLIPBOARD_SERVICE);

        MenuItem mPasteItem = menu.findItem(R.id.menu_paste);
        if (clipboard.hasPrimaryClip()) {
            mPasteItem.setEnabled(true);
        } else {
            mPasteItem.setEnabled(false);
        }

        final boolean haveItems = getListAdapter().getCount() > 0;
        if (haveItems) {
            Uri uri = ContentUris.withAppendedId(getIntent().getData(), getSelectedItemId());
            Intent[] specifics = new Intent[1];
            specifics[0] = new Intent(Intent.ACTION_EDIT, uri);
            MenuItem[] items = new MenuItem[1];
            Intent intent = new Intent(null, uri);
            intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
            menu.addIntentOptions(
                Menu.CATEGORY_ALTERNATIVE, Menu.NONE, Menu.NONE,
                null, specifics, intent, Menu.NONE, items);
                if (items[0] != null) {
                    items[0].setShortcut('1', 'e');
                }
            } else {
                menu.removeGroup(Menu.CATEGORY_ALTERNATIVE);
            }
        return true;
    }

    /**
     * This method is called when the user selects an option from the menu.
     */
    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.menu_add) {
            startActivity(new Intent(Intent.ACTION_INSERT, getIntent().getData()));
            return true;
        } else if (item.getItemId() == R.id.menu_paste) {
            startActivity(new Intent(Intent.ACTION_PASTE, getIntent().getData()));
            return true;
        } else if (item.getItemId() == R.id.menu_search) {
            return false;
        } else if (item.getItemId() == R.id.menu_sort) {
            showSortDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /**
     * 弹出排序选项对话框
     */
    private void showSortDialog() {
        final String[] labels = {
                getString(R.string.sort_time_asc),
                getString(R.string.sort_time_desc),
                getString(R.string.sort_title_asc),
                getString(R.string.sort_title_desc),
                getString(R.string.sort_size_asc),
                getString(R.string.sort_size_desc),
        };

        // 找出当前排序对应的 index，用于 setSingleChoiceItems 选中高亮
        int currentIdx = SORT_TIME_DESC;
        for (int i = 0; i < SORT_ORDERS.length; i++) {
            if (SORT_ORDERS[i].equals(mSortOrder)) {
                currentIdx = i;
                break;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_sort)
                .setSingleChoiceItems(labels, currentIdx,
                        new AlertDialog.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                mSortOrder = SORT_ORDERS[which];
                                dialog.dismiss();
                                // 保留当前搜索条件，只换排序
                                reloadNotes(mCurrentSelection, mCurrentSelectionArgs, mSortOrder);
                            }
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    public void onCreateContextMenu(ContextMenu menu, View view, ContextMenuInfo menuInfo) {
        AdapterView.AdapterContextMenuInfo info;
        try {
            info = (AdapterView.AdapterContextMenuInfo) menuInfo;
        } catch (ClassCastException e) {
            Log.e(TAG, "bad menuInfo", e);
            return;
        }

        Cursor cursor = (Cursor) getListAdapter().getItem(info.position);
        if (cursor == null) {
            return;
        }

        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_context_menu, menu);
        menu.setHeaderTitle(cursor.getString(COLUMN_INDEX_TITLE));

        Intent intent = new Intent(null, Uri.withAppendedPath(getIntent().getData(),
                                        Integer.toString((int) info.id) ));
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);
    }

    @Override
    public boolean onContextItemSelected(MenuItem item) {
        AdapterView.AdapterContextMenuInfo info;
        try {
            info = (AdapterView.AdapterContextMenuInfo) item.getMenuInfo();
        } catch (ClassCastException e) {
            Log.e(TAG, "bad menuInfo", e);
            return false;
        }
        Uri noteUri = ContentUris.withAppendedId(getIntent().getData(), info.id);

        int id = item.getItemId();
        if (id == R.id.context_open) {
            startActivity(new Intent(Intent.ACTION_EDIT, noteUri));
            return true;
        } else if (id == R.id.context_copy) {
            ClipboardManager clipboard = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newUri(
                    getContentResolver(), "Note", noteUri));
            return true;
        } else if (id == R.id.context_delete) {
            getContentResolver().delete(noteUri, null, null);
            return true;
        }
        return super.onContextItemSelected(item);
    }

    @Override
    protected void onListItemClick(ListView l, View v, int position, long id) {
        Uri uri = ContentUris.withAppendedId(getIntent().getData(), id);
        String action = getIntent().getAction();
        if (Intent.ACTION_PICK.equals(action) || Intent.ACTION_GET_CONTENT.equals(action)) {
            setResult(RESULT_OK, new Intent().setData(uri));
        } else {
            startActivity(new Intent(Intent.ACTION_EDIT, uri));
        }
    }
}
