package af.shizuku.poc.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

/** 应用图标以 base64 内嵌，避免依赖资源系统（也便于在纯 JVM 环境渲染）。 */
public final class LogoAsset {

    private static final String B64 =
            "iVBORw0KGgoAAAANSUhEUgAAAQAAAAEACAYAAABccqhmAAAlpUlEQVR4nO2deXxdV3Xvv3ufcweNlizJlufMc+LEiTOXhCQlYSbvUUqhhbaQThRomxZKCNCG"
            + "NgEKCaXQAp8HvAf9dHjQ5rWQAC1JnJDEZHKcETI7tjVZsjXeqzucc/b749wrybIka7jDGdb3g/L5YMv3nLv3Wr+99t5rr60QIsdl195hqvG5997+RlWNzxXq"
            + "h3RoCKmWg68UEYjwIR0WYILq6EtFhCG4SMcEhKg4+2IRUQgG0gl1Im4OfzREEOqDNHoNEadfHCIGtUMausqI068MEYPqIo1bBcTpq4OIQeWRBq0Q4vS1RcSg"
            + "MkgjrhBx/PoiQrAypPGWgTh9MBExWDrSYEtAHD8ciBAsHmmoRSCOH05ECI6ONNACiONHAxGC+ZGGmQNx/GgiQnAk0iAzEMePByIE00hDII4fV0QIQNf7BeqN"
            + "OH98kb6PcQQgnS/MJK7RQOy+tDi+sBBxE4JYTQHE+YWjETcbiYXaxa1ThcoQh2gg8hGAOL+wXOJgO5FVuDh0nlA7ohoNRDICEOcXKk1UbSpyAhDVjhLqTxRt"
            + "KzJhTRQ7RwguUZkSRCICEOcXak1UbC70AhCVjhDCRxRsL7RhTBQaX4gOYZ0ShDICEOcXgkZYbTJ0AhDWhhaiTxhtM1QCEMYGFuJF2Gw0NAIQtoYV4kuYbDUU"
            + "AhCmBhUECI/NBl4AwtKQgjCbMNhuoAUgDA0oCAsRdBsOrAAEveEEYbEE2ZYDKQBBbjBBWA5BtenACUBQG0oQVkoQbTtQAhDEBhKEShI0Gw+MAAStYQShWgTJ"
            + "1gMhAEFqEEGoBUGx+boLQFAaQhBqTRBsv64CEIQGEIR6Um8fqJsA1PuLC0JQqKcv1EUAxPkF4XDq5RN1XwMQBKF+1FwAZPQXhLmph2/UVADE+QVhYWrtIzUT"
            + "AHF+QVgctfQVu1YPEpaHVgqtDY4Ln7r+HC48t4sHHh3iR3ft5dEnhtDKL0brGdFXYenUpJSxjP7LRykwBv78g2dx9Ws30tefoaWliZYm+OyXn+CHd/cAvlCI"
            + "CESLWpQar/oDxPmXhz/yg+MaPvahrVx9+QZ6+7Mkk5pi0UVrRVdnI1/+xrM8+MgB+gezWJbCdaW5o0S1RaCqHy7Ov3yUUhhj+LM/OIM3XrWZ3v4MiYQ19ffG"
            + "gOt6dK9tZHgkz5/+5cO8/Oo4CgXKIMFAdKimCEgeQMBQCiyN7/y/X3b+LMmkdcTv2bb2hcFO8OmPbOPUE9uwbYUxTK0NCMJCVM1KZPRfOkqBwp/Lf/QPz+D1"
            + "V2ympz9DMmEt8G8UruuitaazI83Duwa54ZZHMZ7/97IuEA2qFQVUJQIQ51865QHbM4aPfuCskvNnSSXnd37wIwWtNcYYevszXLCti5v+bBvGGAwGCQSiQbV8"
            + "SqYAAcAP+xWplMUNHz6b11+5sTTy60XP5ZVSpBIWPX0ZLj5/LZ/+2LlYujQd0KICwtxUXABk9F86Sikc19DZnuZ1l62np2/hsH8+DJBKWfT2Z7l0+1o+9qGt"
            + "pJIWnmdEBCJANXyrolYhzr90yvv3He1pPnvjebS3NeA4zoocVilwHENDQxqtHb79f1/gu9/fg9YKz5MuCjuVXA+QKUAdUcoPz9tXJbntpvPZsK6FYrGw4tHa"
            + "GLAsRS6XI5czfOC3TuPa128B/D8XhDIVEwAZ/ZeOH/p7nHnaajZvaObQSBbbrlx2tj/iu/QNZPnwdaez9bTVeJ7BFhEINZX0NYkA6kQ5HL/w3DXc8MGzGBjM"
            + "k0xYmApv22mtUArGJ4q88apNfgKRJ7sDgk9FBEBG/6WjFTSkLa65fD2JhIXnuVV7lm1rJjIFrnrNej55/TkopVBKSbJQiKmUz61YAMT5l47W/qr/lk3NXH7J"
            + "evoPTGLb1QvGjAHbtujpm+Dyi9fxqeu3gZEkobBTCd+TKUA9MLCqNcn73nUSw2NFEonajMSpVIK+/gyXXbSWT/zJ2TQ22LIoGHNWJAAy+i+dhK3xjOG3f+1E"
            + "tm/tYnKygKpRKG6MIZW02N+X4bWXrONNV23EdWVRMMys1AclAqghWiuKjsvxW1q4aFsXg4dyWLq2XWDwRejgcI5rrtzE5g3NGIMsCsaUZVufjP7Lw7I0r7mw"
            + "mzVdjRSLXl0y9LRWFIseWza28LEPn4EryUGhZiW+KBFAjVAKMNDYYPP2t5xI/4HcstJ9K4XWmqGDedZ3NXH5xd1orSRdOIYsSwBk9F86Wvspv9e9+yS0NoBX"
            + "8T3/peCH/B5F1/AXf7qNTeubQA4OhZbl+qREADXAT/qB009p59yzOsnlCoGYc5enAtmc4S1Xb8Ezpq6iJNSeJQuAjP5Lxz+Wa1i/tpEN65rIZIroGi/+zYdl"
            + "KTIZhysuXc+ajjQgC4JhZTm+GQwrjDiuZ2huSrDtjC4mMoXDavvVG/88QoGWFpt3/8/j/KQhS8wiLiypp2X0XzpK4R/BNYarr1zP+PjKjvpWA600Bw/l+KUL"
            + "uznh2FaKTn12J4SVs1QfFamvMqpUcmH72Z2MjDh+5p3B/wkIWivcoseq1jRXXrpOnD9GLFoAZPRfJiVf+tW3HUdD2j68xJeZ56fazPHMRMJmaCjH2645ntbm"
            + "BJ6cGAwtS/FViQBqgNaK0bHC4mv1V1oMFiEw5SKiBsOHrjsNmHtLsFzEpHzMWAg3cjdglVDKX0wzxuC4Bs9dpsPUOO6ybYU2/ovOJVjGcNhWYfkcgevJZSRh"
            + "ZFEmKeH/4ijX9YfDj9qedlIbv/Mbp3D8MW1kM7nAbAHOhVL+eYVC0St9F/97aK1IJDS7nz3Ev/9gD8mk5hcvjlIselP/dmZ9AYMIQr1ZTO1AiQAqhG35Z/xN"
            + "yWE6V6d5+5uOIZ2yeNvrt3BouMBkNh9o5wd/dE/aNg3puU3j0u0buPLSDdgWPPBwPy+/miGV0nzrX55nMjdd1EQp5K7CEHBUhZDRf2FmXs/d1prkgm1dvPOt"
            + "/n76cce04LhwYDCLbelQzZnnrx5s8Dw/Lmhva6TBzx3ixVdGsSzN177zC3r6s+zryQD+NWflj5KIoPYcLQqQCGCZaKVQmqkR7p1vO47XXbaB47a0MDZu8DxD"
            + "b18GpRWJKlb7qRbzbwX6txYDjI5mGR4BjGFNZytaKz51/XbSKfjxPfvZsbOfnz124PDPlEpEgUIEYBmUw31ceOs1m3nDFRs5+YQ2hkdc+vozWJZ/o0+QMv6q"
            + "gWVpyt8wl5ucGuGHXcM1V2zkwm1dvLx3glu/9hTZSZdDI3n/32lwvbk/U6gtC4YHEv4fjmUpjOePYMdsauKS87t57ztOpliEkZEMiYSuWXWfIKMUFIoetq1p"
            + "aUmTmyyQSmq+/b0XeeCRganpgfZXTeWykiqz0DRAIoBForW/oKUUfPzDWzn95A7Wd6fp7ctgWeqI67vjjGf8SsSeZxgZyWJZmsm8w++95xTe8rotPP7UEF/+"
            + "1rP+oqGZEVEJNUcE4ChMLfJ5hvO2dvHm123isou6OXioQG9flmTSliO0M5jZEv46gt9+CVvT05elqSnNFa/ZxMXnr+G739/Dg48MsGffBOBvQUpb1pZ5QwMJ"
            + "/6cv7wB4+5uO4Q9/+zTGMjA+nsXS1LyeX1BZiqF4nle6sViztitN38Akj+we4u//z7Pkcq4/zTIyLag0800DJAKYh7Lzb1rfxGsu6ua6d59MT38GraZX9csm"
            + "GtdZ/3JcdGYexP7+LA2pJK+/ahMXndvJHXft53//6wv+7yklyUQ1QARgDhK2puh4nHpSG5//5Pmk0jY9/Vlsy5pzL3+2jUZZECrpj0lb4zgFDgwWaEin+LVr"
            + "T6SjPcVP7uvliWcPAbI+UG3mtNU4h/9lgzvx2FZuvekiCkWXycnisgp4Rk0IqmkUnmdwPY8N3U0cGimyd/84N9zyKNlJZ9kZhUvZkIlDpDHXNEAmsSWU8n8c"
            + "13DSsa38zSe347hQyBdJJZcXKAXs2P+yqNUpZa0VyYQfaRUKDlvPWM3NHzuPt1y9eWr3ZaE6Bbalpn4sS5XKsLHoH0srLH3450RNwOdCpgD4ju8n7mhu+rNt"
            + "HLtlFUppspN5bGvlN/aGaYpQT8Eyxkytr/T2Zzh2Szt/csZqursa+Po/PocxZmptRmuFVtMOPNc0wbIUrS1JjnbzSaHgksk65bc4/DP0dK5CFKOEI1olbuF/"
            + "OT01ldLccsN5nH1GBweG8riui21X/rru2QRBDILY4UqB43g4rmHj+iZuv3MP9+7s44lnhuf8/Wuu2AiA63gopXFclysvXcd5Z6/BdV0sy5raXSjfh2g8g9KK"
            + "A4NZvvWvL/hHm41CKYOyNA88PMD4RPGIZ4V5p2L2NCDWAlAe+S1LcetfnM8Zp3bQ15/BtnVgymJV4i3C3aGGYtGle20zruvyl1/Yza4nh7jqNeu56Nw1TOZd"
            + "ErZ/29JsxjOQyWSn8wtKx7WnRL1kAMlkktVtRwbDT/78IIcO5UmlEnzhq08xkSniembqCLRt+eXew3S2QQSgRHnkT6Y0N99wHuec0VFK7NGRDPXCiz//zxdc"
            + "GtIJmhptspNFkokk6Qa/r1wXhoYmSlG+Kv8PrVnU8WvPMzNCfAMlkVi1qpl02teJocEMjQ0JDo3m+dp3nqNY9Hj0iaGqfvNqIALAjDm/rfnsJ7Zz5mkdDAz4"
            + "zi8EgblN0K9TqLAsjeO4UyOvwj+YVGk8z5s6ypxM2KVo0WJ1m03Rgbvu288/3f4ye3smKv7sajFbAA5rtTg4fzm1N5XUfObG7ZxzZgcDg1lSKcnlDwbzm2C5"
            + "DqHn+WXLbUtjW7oqzu8/T089w89g9CgUCvT0ZRg4MME1V2xk+zkdVXl2tZjt47Eb8rSGVMriMx/fztbTO+jpzZCyteSg151wbJqWS6MlkxY9fRP87ntOr/cr"
            + "rYhYCYBVSvL58w+cyTlndtB/IEMqZYfA7KJO+HrAdT06Opr43FeeqPerrIjYCIBdyiY7bkszp53UzuDBPLalMEYqU9SX8Dk/+G9tWYqhg5P1fpUVEQsB0Nof"
            + "+Y/b3MLnPnkBqbSF48y8oisc4We0CH+bu67BDmG5t5lMvX1UFwC18jPHjtnUzOc/tR3bTpDNFrHtuRb9gm2UnmcO23P2jAllMkqQ23ixeJ4hnVQkQygAM309"
            + "0qnAWvkFLNd2NvLFmy4EZchmsovI8Jv5d8FICPI8Qzpt+amwpbRXy1IYIJsN3oWjRxJ+py/jeh7tbWl27Ozj2RdG6/06KyLSAgB+jvgF53TS2pqkt3+C1JIr"
            + "+PiJIfXEGGhosNnXM8HDjw/yyt4Jio7LKSesYuvpHRy/pZVc3j36B9WF6Dj+FAYaG2z29U4wMpqv99usiMgKQHlEfMMVG/nQ75xB30CWZGK5uf31iwiMMaRS"
            + "Nk88c5Avfv0ZDg7npuoP/uyxQdLpV3jX/ziON//ylsNu6akvEXT6WXgG0klrKqksrIRvArMI/MMahlNPXMVHPnAWAweyWBXz29qtE5SzFff3TPB333iW8UyR"
            + "tlVJUklNKqlpbUlgacU3/vF57n2wj3TaqvOaQLDXUCqB5xlS6RR7Xh3jm//yYqidHyIqAOAf+njDlRsZzzhQOkZaWap/Ut7zDKmUxSNPDjE8mqchZeE4ZuoI"
            + "rOsaLK1Ipy1+dM9+xsaLpQtJq/ZKszDUoh2ChlIKpRSTk87RfzngaIjWDkC5eszv/+YpvPGqzYyO5+dZ8a8k1XMAy9IcPJSj6Jg5Zx+u55+h39uTIZ93qU2d"
            + "0ng5/FwMHsqF6qq32ZR9PlIRQHmUX7+2ke3ndHFwOE/CooZpvhV2DAVO0WPLxmbSSYuFcpZsW9VgeUIc3zOGlmaLr3/nF6XqxiFWASIkAKp0k7VWils+vp3O"
            + "jkYKBQel6vEVZ4fGy3McSytyeZftZ3expis9VR+vPPIoBbalyUw6nHpCGy1NCZxS+azqfAdBaRgfdw67Cj3MREcAUHjGcOkF3azpamJsdLIGof9SWbozuZ5/"
            + "6/D733UynR1pxieKOI6fAOQ4htHxAhvXN/POtx1HYsWHmsTZF6JYdFnX1cSdP3mFF14ZKxUECXdbRWIbUKnpqizvePMxuK4p1YsLcucs5t1UqRiGx9bTVnPj"
            + "H5/N3ff3svvpg4yOFWhvS3HKCW286Zc3sX5tI7m8N8/dhEFuh3DgeYaGhjQv7hnnh3f3opQvzmEn9ALgV/NVpFOa33nPqWxc38DYWCaAo/9yKBW8UJAvOGzs"
            + "buQ9v3ICv/LmY/3adlqRSlkoYDIfnbA0mBgsy8ZxPfb3+RfEhKkU2HyEXwBKK1/daxq59prN9PRPkIiE8x+OUopC0QUUCVuhlB/u+8k/Rpy/yhgDjY3w/R/v"
            + "jVRbh14AyiWbf+83TmZ0wh8Vo0o5vPfzAKajg3qnKkcdzzMkE5q9+zPcu7MfgyEqtwboMOcAlGvEbzurg5OOX0UhX0CcQag0ruuxur2B//fDV5jI+MlWUQj/"
            + "L7v2DhPqXQCtIJW0uPqyDbS3pSgWw3AqTggTnufR2trI8y+Pcu/O/lJtiaCcuVg5oRWAqSIfW1q4+rUb2d+bCX1xBiGYWJbmzrv2MTZeABPuwz+zCb3HNKQ1"
            + "k3mwwr+aIQQQrTQHBjP88K79/sm/iG2phlYAygkYH3zf6eRybmQWZYTgUCi4rOlq4F/+40Uc199pidLoDyEWAPCPynrRmY4JAcLzDKtWNfDsCyM8+vhB/8+i"
            + "5v2EXADe966T2LyphVwuJ4t/QkUxpf/ec38vQ8M5//9Fz//DLQCWVjU6/irECWMMTY1pJibyfPf7e0qhfwS9nxALwHlbO3n9L2/kwGC2aldDCfHD8/ziMZP5"
            + "PLd+7Rn/yvCQl/1aiNB6jucZGhsSoT+NJQQLz3i0tae5/6F+Htnt3/4bZRsL7eZZV2eafN5Dpv7hZmpkrUU9k6Pg12BMMDKc45///RUUKhIn/hYitBHAB993"
            + "FmNjeQn/Q0r5qu9EQpNM6NI1bfUbbZVSOI5L66oUOx7sZahU8iuqoX+Z0HpPNjMZ6ppscaex0UZrGDqU49WeCfIFj3TKqltl40LRobOzgQce6uMr33rOF6SI"
            + "Jf3MRWinAFpH40BG3DDGkExaPPDwAN/7wR729WXA+Fe2X3zeWt56zWY2dTeRmSzWbGvXGINt2Shl8d87ekoFZqI/+kOIIwBx/vDhGUNDg82OB/v4m394mlf2"
            + "TZSub1MUix53/GQff3XbbvbsnyCdql0kYIyhpSXNX39xFzsfO+CXl4v43L9MaAVACBfG+Fe0D4/k+d4P9qCAhtThhVvaViXZ35fhf/3Tc+TyLlblbnNZFI89"
            + "ORS7hDIRAKEmGGNIJDT7ejJMZBxs+8iSWo7j0dyU4KmfH+KFV8ZWcJXb0lDKv2Tlve84Ec8zsZj7lxEBEGqGMZBIaLSef35tSnexDg3nS45Yq3UAOH9rR02e"
            + "FSREAISaoLWiUPDYvKGZjtVpHMebM9zWWuE4hpZGu3TCs3aj8XgmfgVlQisAnhwDDB3GQFOjzbXXbEFb/qUnllZTd+3ZlmZ8osDJx6/i5ONbKToetYoAlPIX"
            + "IuOy+FcmtALQ0tIU2QMaUUUpmMy5XLJ9LR/4zVPpaEsxkXXI5x1yeYfR8QLHbW7hul8/mZbmJK7r1STXwxhFPp+ne20DZ57SDhCpyr8LEdo8gK9/+yl+972n"
            + "Mzo6KdmAIUIpKBRdXnvxOk4/uZ1Hdg/SNzCJ1ooN3Y1sP7uL1e1J8vNeclJ5tFbk80U2rGvm8kvW8dQvhrEs8NyaPL6u2Pfe/kYVxsrAr+zLkEzqGK3XRot8"
            + "waVzdZo3XbUZ1zMomCq4mcu7NR+BlVI4BsYnCjV9bj259/Y3qtBGAKmEJpeTdYCwUp5zFw/7U3/Vv17ht1Z+hmmcCO23feypg9y7s4f1a5twnBjEahHEv9Zt"
            + "5o+q//mOmK0rhVYAPM/wnz/aS09/hmRS6gIIwnIIrQAAPPfSqF/BRWqCC8KyCK0AaKVQWvGT+3poaqxNyqggRI3QCoCfJGb40d29jI7l0XZ8TnAJQqUIrQB4"
            + "nsG2NAcOTnLnT/ayZnUjboTubBOEWqDB3w+s94ssB8f1UCjuvGsfvQMZGhsbJEVYEBZB2edDGwHA9I7NgaEcd9/fRyJhxW0XRxBWRKgFoIxWin/7wR4sC1JJ"
            + "W9YCBGGRhF4APGNAQSbrcPNtj2HwU0pFBATh6IReAMBfEHQ9w08fHuCZ54ZpbExTy3PkghBWIiEA4Jec0krxjX9+nmRSya3BwrKI27AxJQBh3QkoY4zfeb19"
            + "Ge66dx/ruptkW1BYNMYYNH7h0qgz09cjlkNrcFz43FeewjOGSy5YT26yELsyT8LS0ZYmm3c5NOIfB45LJBCZKQD4UYBCYYAvfPUZMAqttaQJCwtijEdzUyMv"
            + "vDTCv92xZ6pKcByIlACAvyugtb81+PXvPENHRxqto33Dq7ByjDGl+oT1fpPaErEpgI/nAcpw5137cVzDB37rVLKTUjNAWBjXGD+KjJEIHBYBhH0hcCZeaVfg"
            + "v3b00H8gS2tLA45TuzpzQvhoTifq/QpVZ7aPR24KMBvbUnzuK08znsnR1JSgWHTq/UpC0PBzyXj2+UP1fpOaE2kB8IzB8+ClPWN85C8eYjLn0NraLNuDwjQG"
            + "jAeWpfj2914CKF1IEg8iLQBQXhRU7O3N8NFPP8LQwRx2QsuioDC916f8daPmxuhPAWZzhABEaR2gjOcZkgnNq/sz/OePX6RrdQNFx4uRzgtTmBk/JTwPUikw"
            + "ETeIuXw78hFAmaLjYVmKn/y0n/t29rN+XTOFoiuLgjHHcT06Oxv459tfYn9fFss68tbiKBMbATDGjwTGxgvcdOvj7Hz0AGvXNFMoyKJgLJg16k/9cSk6HBnN"
            + "4xTjFxXOKQBRnAYAU3u8ngc3fX4XD+0aYO1aiQQiyxzh/my01uQLLsVibe4hrBfz+XRsIoAy/qEhQ6Ho8YnP7uJnj5REoCCJQpHhKE5fxvM8Wlsb2fXkQb7/"
            + "33v968FikgJcJnYCAL4IaK3AwKdve5xHdw2wdm1T5EeByLNIx59NY4NV8VcJC/MKQFSnAWU8z2Aw5AseN9zyGA89Ni0CskUYMpbp+P6hH5efPz8y/TkRZCFf"
            + "jmUEUKYcCSgUN33hcR7dfYDVqxuwLC1pw0FnEfP7o+F5Ctu2+Md/e7n0kRFVgAWItQDA4ZHAx295jOs/+RCup2hqlLThQLJCpy/jeYZEQrO3Z5xk0ort1G9B"
            + "AYj6NKDM9O6A4Znnh/n4zQ+TL7g0Njb4dw/EohUCiqEio/1sHNejsyPNd//zJQ6N5LAtHcmS8kfz4dhHAGWMmZ4SvPTqOB/99KMUCh6NDQkKRdkhqDkVdvjZ"
            + "H2vZmrGJYmkLmFgl/8xEBGAW5SvHXtk3zg03/wzH8ejs8A8QxdRGak+V2rn8sa7rsbq9kd1PDfHThwbQWsWmAtBsFhXcXnbtHbFrnfLdAt1dDfzShev4vfee"
            + "wuBQdurvhApRZcua6+PLQn7jZx/jpT1jKKKZ/ruYKbxEAPPgeQalFP2Dk3z3+y9z29efomtNI1pruX+wElQpxJ/9iNko5Qt7Op1mb8/EVGJYXFmUAMRlMXA2"
            + "5bsGLEvxg//ax5e+9jSplCadTktNgaUweyGviiH+0R5RKLp0dzfy73e8gOf5R8UjOPgv2mclAjgKnjG4rm8o//Hjvbzjunt45PE+1qxtwnEkaWhequzscz3u"
            + "aHieIZm0GByc5P6H+nEc6TsRgEVSHi3yBZfP/v3T/PTBPjpWN2DbVryThuYa3WvgV8t5nGcMq1pT3Lezn5f3TpCwpTDMkqw2jouBs1GqtF2o4PhjW/nEH59L"
            + "e2uCsUyehFXS06hrQR2tYLmPNsaglIWlFe+//j5GxwuRDP1haVN2iQCWSDlpyAAvvDzGjZ95mIlsntVt/lVkjls6Uz7fyFjDsHjJHO2d6/TulXi06xra2lL8"
            + "8O5XGRkrxKru30IsuRUkCphGK1UKK5Ncsr2b63//DAoFGB6ewLZXcMKsWrYZsp6r1Osaz4AGO5Hgj258gJ6+7FRdiKix1AX7SF4MUivKdw+MjhW48669ZLNF"
            + "Lr9kA5ecv4bhkRye62ItJ8U0ZI5aaSr99V3XY+2aZr57+8v09GWxLU3RiaD3L4NljTUSBRyOUtP7yxj4yB+exQXndGJZNplMnkRCZlrzUW1DMgYsy8JxXP7o"
            + "kzsZGJxEqXhv/c1ELLMClOsNWpZCafjcV57kgx9/iJGxHBvWNwFI8tAsarGcoJTCcVza2pLc/3A/A4M5//LYCDr/cln2bFOigLmZGQ10daS5ePsa3n3tSaRS"
            + "CbLZLFqDUvHR3XoaSdHxWLumiXt+2svNX9qNbWlcL5pnOpabrBcfS6wR5WhAoRg8mOM/frSX93zoHn5498us624ikUjiutFPIKr3ZocxYFuabKbAXff3lHZu"
            + "TCSdfyUsWwDimh68WAz+AqHWilze5avffo6//MJu9uwbpb29CaWg6LihrjUQoJ3Cw/CLe3q0tzfw3EsjPLRrEKWie+JvJb4ouwBVxPNPmgD+luE9D/Tys10H"
            + "OPu01dz4R1tJpRMMDExg23q6UGmACYv7OI7LqtY0/QNZvvzNn2NZCiNLMHOyYouTtYDFY2konyE6+/TVXHHpBq65chPZrIdTLFIoONh2bWdlUes8Yzxs2yab"
            + "K3LDXz/K/r7s1NHuKLLSSFzWAGpI2fm1Vux+5hC3fu0p3v/H9/HE0wO4Hqxb10TR8fCMh+uZRSfmreQnSvir/tC5OsVDjw1OX/UVUeevBBWJOSUKWDpaT5ch"
            + "Azj9lDauvmITr7tsE7lJg+d55PN5PM/DTljR89YqUCy6rFvXzN339fC5rzyF53lE+dR2JdbhKjbpFBFYDmbqFGFZCE45oZ13vGULJxzfRlM6QVNTgsHBCSxL"
            + "YVkSsM1Hseixbl0TOx7o5Za/fcJ3fBPdUh+VWoSXRcC6Mp2UUl4A/MWLw9x06zBKwdWXb+C1v7SeC87uIpuHzEQegELRQYEIQoli0aO7u4l7ftrDX33xCWD6"
            + "wJawMBVddpYoYOWUF6zKx44tS3H+OV2sak3y/nefQm6ywJo1zbguHDqUAaj5wmFQUAoKBT/sv/fBXm7+2yf9ex6Mf/w3qlRyC14igIBRXrAqbwu6rmHnowcA"
            + "2PFAH6taE1z362dgvCJXXrYBY+DgwRzG+OsGvmhEXxA8z6/U1N3dzI77+/j0bbuB6XoNwuKo+MazRAGVRSlfCIx3ZO36yy9ah20rfuvXTiCVTJJOJ9EaRkYy"
            + "UxWMoiYGSimKRZdk0qazI8W9Dw7wV7ftwitta0Sxuu9MKp2AV5XMExGB6qHUdB2Csq23tiTQWvMH7z2F5pY0Z53aQXMjFF0YGsrM9SmBTzqaj6Lj0dKcYmS0"
            + "yDPPHeTzf/8knonHyF+N7FuZAoQMY8AtWbqlFSgYGy8CcPOX/AWw117STXtrI4mk4Td+5dQjCl/kcjkKBQelFKpU9TjI+GnTfqWl1e1NDI9m+MRnHmVvb6Z0"
            + "+Cr6zl8tqtbzEgXUjvJ5gvKW4szEl43rm3A9j5OPXcV7fvVEDg3nWL+2kfXdTTie7zgHBjO+ISiFwjDbLOoZLZTn+mvWNDE+XqRvIMMtX9pNT38WSyvcmCT5"
            + "VOvsTVV7VkSgPliWX/HOM8yZBbftrE7OP6eT0bECrc0J3v7W43GK5VV1P5d+5iGlyclcqRaigpJAVCtq8DwzdYbCtjW2bdPRnmDHzgPsuL+HHTv7gOlpUByo"
            + "5sE7mQJEkJmn3vQMTzb4x5R3PTnErieHpv783p39/r/z4G1Xb+acrZ2Mjeb9bEUUmzasIp2erqFnDAwOZubdZy+fglzSO3v+EelkwqazPY1lwciIw959I3zq"
            + "b17g6V8M+5+tlb/jERPnrzZVj+0kCggeWivK/jlflDCTX33rsaztaiGfz5fWDDRvuOoYksm5C2sWCjCRyR4mPkejtbWBVAr6+jLs2NlP26oUDz7SzwMPH5j6"
            + "HcuK7pHe+aj2sfuaTO5EBILNzNHamMUVzdh2ZgeWrcGbTrctJzGdeVo773zrcRw6lPN/ZwHKZbv+7ps/xzOK4eEcz700evjvaH+VL26Dfi1qbtRsdUdEQBAW"
            + "T60K7kQrS0QQhCVRMwGQEmKCsDhq6Ss1jQBEBARhYWrtIzWfAogICMLc1MM3ZA1AEGJMXQRAogBBOJx6+UTdIgARAUHwqacv1HUKICIgxJ16+0Dd1wDq3QCC"
            + "UC+CYPt1FwAIRkMIQi0Jis0HQgAgOA0iCNUmSLYeGAGAYDWMIFSDoNl4oAQAgtdAglApgmjbgRMACGZDCcJKCKpNB1IAILgNJghLJci2HFgBgGA3nCAshqDb"
            + "cKAFAILfgIIwH2Gw3cALAISjIQVhJmGx2VAIAISnQQUhTLYaGgGAcDWsEE/CZqOhEgAIXwML8SGMthk6AYBwNrQQbcJqk6F86ZlIuXGhnoTV8cuEMgKYSdg7"
            + "QAgvUbC90AsARKMjhHARFZuLxJeYiUwJhGoSFccvE4kIYCZR6yAhOETRtiInABDNjhLqS1RtKpJfaiYyJRBWQlQdv0wkI4CZRL0DheoRB9uJ/BeciUQDwmKI"
            + "g+OXiXwEMJM4daywPOJmI7H6sjORaECYSdwcv0wsv/RMRAjiTVwdv0yspgBzEXcDiDPS9xIBHIZEA/FAHH8aaYg5ECGIJuL4RyINsgAiBNFAHH9+pGEWgQhB"
            + "OBHHPzrSQEtAhCAciOMvHmmoZSBCEEzE8ZeONNgKETGoL+L0K0Mar0KIENQWcfzKII1YBUQMqoM4feWRBq0yIgYrQ5y+ukjj1hARg8UhTl87pKHrhIjB4YjT"
            + "1wdp9IAQN0EQhw8G0gkBJiqiIM4eXKRjQkhQhUEcPXxIh0WQagmEOHj0+P8oskorZWsYegAAAABJRU5ErkJggg==";

    private static Bitmap cache;

    private LogoAsset() {}

    public static Bitmap bitmap(Context c) {
        if (cache != null && !cache.isRecycled()) return cache;
        try {
            byte[] data = Base64.decode(B64, Base64.DEFAULT);
            cache = BitmapFactory.decodeByteArray(data, 0, data.length);
        } catch (Throwable ignored) {
        }
        return cache;
    }
}
