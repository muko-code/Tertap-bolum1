package com.tertap.app.writer;

import static com.tertap.app.writer.Book.*;

final class Guide {
    static final String TITLE = "Tertap Rehberi";

    static Book create() {
        Book book = new Book(TITLE);
        book.author = "Tertap";
        book.pages.clear();
        page(book, "Tertap'a Hoş Geldin",
            "Bu kitap senin deneme alanın. Bir cümleyi değiştir, bir satır ekle. Yazmayı bıraktığında Tertap kendiliğinden kaydeder. Alttaki şeritte Kaydedildi yazısını görebilirsin.",
            "Her sayfa istediğin kadar uzayan bir kart. +SYF yeni kart açar. < ÖNC ve SONR > ile kartlar arasında dolaşabilirsin.",
            "İki parmağını açıp kapatarak yazıyı büyüt ya da küçült. Sözcükler ekrana yeniden yerleşir. Tertap'ın yerleşik Türkçe heceleme motoru satır sonundaki sözcükleri TDK kurallarına göre otomatik ayırır. Kitabın metni değişmez.",
            "İstasyonun karşısındaki küçük kırtasiyenin kepenkleri henüz açılmamıştı. Çantamdan çıkardığım defterin arasına sıkıştırdığım bileti görünce, yolculuğumuz boyunca karşılaşabileceğimiz insanları düşündüm. Belki bütün hikayeyi pencereden dışarıya bakan o sessiz yolcunun gözlerinden anlatabilirdim. Tren yaklaşırken defterimi dizlerimin üzerine yerleştirdim ve ilk cümleyi yazdım.");
        page(book, "Tuşlar ve Biçimlendirme",
            "İki sırada yedişer tuş var. # BLM yeni bir kartta ortalı bölüm başlığı açar. ## bulunduğun paragrafı alt başlığa çevirir. Yeniden dokunursan gövde metnine döner.",
            "Hizalama tuşuyla iki yana yaslı, sol, orta ve sağ hizalamalar arasında gez. Klavyede Enter yeni paragrafı yine iki yana yaslı başlatır. TAB yalnızca ilk satırı içeriden başlatır.",
            "- ile konuşma aç. Bir sözü seçip \" tuşuna basarak tırnak içine al. Kesme işareti ' ve üç nokta ... hemen yanında. GERİ ve İLERİ son değişiklikleri geri alır ve yineler.",
            "--- bir sahne ayracı ekleyip seni alt satıra geçirir. Sol çekmecedeki dişliden bu tuşu GİT veya >_ ile değiştirebilirsin.");
        page(book, "Komut Merkezi",
            "Alt tuş barını sağa kaydır. Komutu yazıp klavyeden gönder. Komutlar kitaba eklenmez.",
            "duraklat kitabı kapatır. bitir künyeyi onaylatır ve kitabı kilitler. devam düzenlemeye açar.",
            "sayfa ile kart seç. sayfa 2 ikinci karta gider. sayfa sil onay ister. bölüm yeni Dönüş başlık ekler. bölüm Dönüş o bölüme gider.",
            "punto 18 yazıyı büyütür. tireleme aç ve tireleme kapat satır sonlarını ayarlar.",
            "ad Kayıp Bilet ve yazar Deniz Kaya ile künyeyi değiştir.",
            "kitap yeni Gece Notları ile Diğer rafında bir kitap aç. raf yeni Romanlar ile raf oluştur. taşı Romanlar/ açık kitabı, taşı diğer/ kitap Gece Notları ise adı verilen kitabı taşır.",
            "Romanlar/ kitap yeni Babacan ile rafta kitap oluştur. Romanlar/ kitapları listeler. Romanlar/ Babacan kitabı açar. Romanlar/ kitap sil Babacan silmeden önce onay ister. Çekmecede açık rafın yanındaki + ile de kitap ekleyebilirsin.",
            "/yağmur ve bul yağmur aynı aramayı yapar. rehber komutları gösterir. kılavuz bu kitabı açar.");
        return book;
    }

    private static void page(Book book, String heading, String... paragraphs) {
        Page page = new Page();
        page.lines.set(0, new Paragraph("# " + heading, Align.C, false));
        for (String text : paragraphs) page.lines.add(new Paragraph(text));
        book.pages.add(page);
    }
}
