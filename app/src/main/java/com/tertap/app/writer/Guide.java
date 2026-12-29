package com.tertap.app.writer;

import com.tertap.app.R;
import android.content.Context;
import static com.tertap.app.writer.Book.*;

final class Guide {
    static Book create(Context context) {
        Book book = new Book(context.getString(R.string.intro_title));
        book.author = context.getString(R.string.app_name);
        book.pages.clear();
        for (int id : new int[]{R.array.intro_welcome, R.array.intro_keys, R.array.intro_commands}) {
            String[] lines = context.getResources().getStringArray(id);
            Page page = new Page();
            page.lines.set(0, new Paragraph("# " + lines[0], Align.C, false));
            for (int i = 1; i < lines.length; i++) page.lines.add(new Paragraph(lines[i]));
            book.pages.add(page);
        }
        return book;
    }
}
